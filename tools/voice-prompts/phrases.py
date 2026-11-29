#!/usr/bin/env python3
"""Prompt keys and texts of Spot Voice's spoken answers (German and English).

Single source of truth for the texts. The keys must match what the Kotlin composers
(apps/voice/.../speech/Composer.kt) emit; PromptCoverageTest checks that against the committed
assets/prompts/<lang>/index.tsv. Key grammar: README.md.

    python3 phrases.py            # writes build/phrases.<lang>.tsv, prints counts, lints
    python3 phrases.py --check    # lint and counts only
"""
import argparse
import hashlib
import os
import re
import sys

LANGS = ("de", "en")
# Words that could wake the Spot (or another speaker) when it hears itself.
BANNED = ("alexa", "alex", "jarvis", "claude", "chatgpt", "alles klar")
KEY_RE = re.compile(r"^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$")
# Budget for the final (slow) voice, see README.md.
MAX_CLIPS = {"de": 900, "en": 700}

WEEKDAYS = ("mon", "tue", "wed", "thu", "fri", "sat", "sun")
CONDITIONS = ("clear", "mainly_clear", "partly_cloudy", "cloudy", "fog", "drizzle", "rain",
              "heavy_rain", "freezing_rain", "rain_showers", "snow", "snow_showers",
              "thunderstorm", "unknown")
ERRORS = ("spotify_failed", "station_not_found", "no_internet", "no_weather", "clock_missing",
          "not_supported", "generic")
DATE_OFFSETS = ("yesterday", "today", "tomorrow", "day_after", "other")
WX_OFFSETS = ("today", "tomorrow", "day_after", "other")
ALARM_WHEN = ("today", "tomorrow", "daily", "weekdays", "weekends") + WEEKDAYS
ALARM_KINDS = ("alarm_set", "alarm_next")
SECONDS = tuple(range(1, 10)) + tuple(range(10, 60, 5))
TEMPS = tuple(range(-30, 46))

# Optional whole sentences for the most common values (seconds after rounding).
WHOLE_TIMER = tuple(m * 60 for m in (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 15, 20, 25, 30, 40, 45,
                                     60, 90, 120)) + (30,)
WHOLE_SLEEP = tuple(m * 60 for m in (15, 20, 30, 45, 60, 90))
WHOLE_SNOOZE = (5, 9, 10)


# ---------------------------------------------------------------- numbers ----

_DE_ONES = ["null", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun",
            "zehn", "elf", "zwölf", "dreizehn", "vierzehn", "fünfzehn", "sechzehn", "siebzehn",
            "achtzehn", "neunzehn"]
_DE_TENS = {20: "zwanzig", 30: "dreißig", 40: "vierzig", 50: "fünfzig", 60: "sechzig",
            70: "siebzig", 80: "achtzig", 90: "neunzig"}


def de_cardinal(n):
    """0..99 as a German word ("eins", "einundzwanzig")."""
    if n < 20:
        return _DE_ONES[n]
    tens, ones = n - n % 10, n % 10
    if ones == 0:
        return _DE_TENS[tens]
    unit = "ein" if ones == 1 else _DE_ONES[ones]
    return unit + "und" + _DE_TENS[tens]


def de_ein(n):
    """Cardinal before a noun: 1 -> "ein" (ein Uhr, ein Grad)."""
    return "ein" if n == 1 else de_cardinal(n)


def de_ordinal(n):
    """1..31 as "erste" .. "einunddreißigste"."""
    special = {1: "erste", 3: "dritte", 7: "siebte", 8: "achte"}
    if n in special:
        return special[n]
    if n < 20:
        return de_cardinal(n) + "te"
    return de_cardinal(n) + "ste"


_EN_ONES = ["zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen",
            "eighteen", "nineteen"]
_EN_TENS = {20: "twenty", 30: "thirty", 40: "forty", 50: "fifty", 60: "sixty", 70: "seventy",
            80: "eighty", 90: "ninety"}


def en_cardinal(n):
    if n < 20:
        return _EN_ONES[n]
    tens, ones = n - n % 10, n % 10
    return _EN_TENS[tens] + ("" if ones == 0 else "-" + _EN_ONES[ones])


def en_ordinal(n):
    special = {1: "first", 2: "second", 3: "third", 5: "fifth", 8: "eighth", 9: "ninth",
               12: "twelfth"}
    if n in special:
        return special[n]
    if n >= 20 and n % 10 != 0:
        return _EN_TENS[n - n % 10] + "-" + en_ordinal(n % 10)
    word = en_cardinal(n)
    if word.endswith("y"):
        return word[:-1] + "ieth"
    return word + "th"


# ------------------------------------------------------------- languages ----

DE = {
    "fixed": {
        "s.ok": "Okay.",
        "s.timer_cancelled": "Okay, Timer gelöscht.",
        "s.no_timer": "Gerade läuft kein Timer.",
        "s.alarm_cancelled": "Okay, Wecker gelöscht.",
        "s.no_alarm": "Es ist kein Wecker gestellt.",
        "s.sleep_cancelled": "Okay, der Einschlaf-Timer ist aus.",
        "s.help": "Sag zum Beispiel: Timer für zehn Minuten. Spiel Radio. "
                  "Oder frag: Wie wird das Wetter morgen?",
        "s.not_understood": "Das habe ich leider nicht verstanden.",
        "s.rain_likely": "Regen ist wahrscheinlich.",
        "s.err.spotify_failed": "Das konnte ich auf Spotify nicht abspielen.",
        "s.err.station_not_found": "Diesen Sender habe ich leider nicht gefunden.",
        "s.err.no_internet": "Ich habe gerade keine Verbindung zum Internet.",
        "s.err.no_weather": "Ich habe gerade keine Wetterdaten.",
        "s.err.clock_missing": "Die Uhr-App antwortet gerade nicht.",
        "s.err.not_supported": "Das kann ich leider noch nicht.",
        "s.err.generic": "Da ist leider etwas schiefgegangen.",
    },
    "leadins": {
        "p.time": "Es ist",
        "p.timer_set": "Okay, Timer für",
        "p.timer_left": "Noch",
        "p.sleep_set": "Okay, ich stoppe die Musik in",
        "p.snoozed": "Okay, ich wecke dich wieder in",
        "p.volume": "Die Lautstärke ist auf",
        "p.wx_now": "Gerade sind es",
        "v.at": "um",
    },
    "alarm": {
        "alarm_set": "Ich wecke dich",
        "alarm_next": "Dein Wecker klingelt",
    },
    "alarm_when": {
        "today": "heute um", "tomorrow": "morgen um", "daily": "jeden Tag um",
        "weekdays": "montags bis freitags um", "weekends": "am Wochenende um",
        "mon": "jeden Montag um", "tue": "jeden Dienstag um", "wed": "jeden Mittwoch um",
        "thu": "jeden Donnerstag um", "fri": "jeden Freitag um", "sat": "jeden Samstag um",
        "sun": "jeden Sonntag um",
    },
    "days_adv": {"mon": "montags", "tue": "dienstags", "wed": "mittwochs", "thu": "donnerstags",
                 "fri": "freitags", "sat": "samstags", "sun": "sonntags"},
    "and": "und",
    "weekday": {"mon": "Montag", "tue": "Dienstag", "wed": "Mittwoch", "thu": "Donnerstag",
                "fri": "Freitag", "sat": "Samstag", "sun": "Sonntag"},
    "date_lead": {"yesterday": "Gestern war {wd},", "today": "Heute ist {wd},",
                  "tomorrow": "Morgen ist {wd},", "day_after": "Übermorgen ist {wd},",
                  "other": "Das ist {wd},"},
    "months": ("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August",
               "September", "Oktober", "November", "Dezember"),
    "wx_day": {"today": "Heute", "tomorrow": "Morgen", "day_after": "Übermorgen", "other": ""},
    "wx_cond": {"clear": "sonnig", "mainly_clear": "überwiegend sonnig",
                "partly_cloudy": "leicht bewölkt", "cloudy": "bewölkt", "fog": "neblig",
                "drizzle": "Nieselregen", "rain": "Regen", "heavy_rain": "starker Regen",
                "freezing_rain": "gefrierender Regen", "rain_showers": "Regenschauer",
                "snow": "Schnee", "snow_showers": "Schneeschauer", "thunderstorm": "Gewitter",
                "unknown": ""},
}

EN = {
    "fixed": {
        "s.ok": "Okay.",
        "s.timer_cancelled": "Okay, timer cancelled.",
        "s.no_timer": "There's no timer running.",
        "s.alarm_cancelled": "Okay, alarm cancelled.",
        "s.no_alarm": "There's no alarm set.",
        "s.sleep_cancelled": "Okay, the sleep timer is off.",
        "s.help": "You can say, for example: Timer for ten minutes. Play the radio. "
                  "Or ask: What's the weather tomorrow?",
        "s.not_understood": "Sorry, I didn't catch that.",
        "s.rain_likely": "Rain is likely.",
        "s.err.spotify_failed": "I couldn't play that on Spotify.",
        "s.err.station_not_found": "Sorry, I couldn't find that station.",
        "s.err.no_internet": "I'm not connected to the internet right now.",
        "s.err.no_weather": "I don't have any weather data right now.",
        "s.err.clock_missing": "The clock app isn't responding right now.",
        "s.err.not_supported": "Sorry, I can't do that yet.",
        "s.err.generic": "Sorry, something went wrong.",
    },
    "leadins": {
        "p.time": "It's",
        "p.timer_set": "Okay, timer for",
        "p.timer_left": "Your timer goes off in",
        "p.sleep_set": "Okay, I'll stop the music in",
        "p.snoozed": "Okay, I'll wake you again in",
        "p.volume": "The volume is at",
        "p.wx_now": "Right now it's",
        "v.at": "at",
    },
    "alarm": {
        "alarm_set": "I'll wake you",
        "alarm_next": "Your alarm goes off",
    },
    "alarm_when": {
        "today": "today at", "tomorrow": "tomorrow at", "daily": "every day at",
        "weekdays": "on weekdays at", "weekends": "on weekends at",
        "mon": "every Monday at", "tue": "every Tuesday at", "wed": "every Wednesday at",
        "thu": "every Thursday at", "fri": "every Friday at", "sat": "every Saturday at",
        "sun": "every Sunday at",
    },
    "days_adv": {"mon": "Mondays", "tue": "Tuesdays", "wed": "Wednesdays", "thu": "Thursdays",
                 "fri": "Fridays", "sat": "Saturdays", "sun": "Sundays"},
    "and": "and",
    "weekday": {"mon": "Monday", "tue": "Tuesday", "wed": "Wednesday", "thu": "Thursday",
                "fri": "Friday", "sat": "Saturday", "sun": "Sunday"},
    "date_lead": {"yesterday": "Yesterday was {wd},", "today": "Today is {wd},",
                  "tomorrow": "Tomorrow is {wd},",
                  "day_after": "The day after tomorrow is {wd},", "other": "That's {wd},"},
    "months": ("January", "February", "March", "April", "May", "June", "July", "August",
               "September", "October", "November", "December"),
    "wx_day": {"today": "Today", "tomorrow": "Tomorrow", "day_after": "The day after tomorrow",
               "other": ""},
    "wx_cond": {"clear": "sunny", "mainly_clear": "mostly sunny", "partly_cloudy": "partly cloudy",
                "cloudy": "cloudy", "fog": "foggy", "drizzle": "drizzle", "rain": "rain",
                "heavy_rain": "heavy rain", "freezing_rain": "freezing rain",
                "rain_showers": "rain showers", "snow": "snow", "snow_showers": "snow showers",
                "thunderstorm": "thunderstorms", "unknown": ""},
}


def _cap(s):
    return s[:1].upper() + s[1:]


# German ----------------------------------------------------------------------

def _de_one(dat):
    return "einer" if dat else "eine"


def _de_dur_s(n, dat=False):
    return _de_one(dat) + " Sekunde" if n == 1 else de_cardinal(n) + " Sekunden"


def _de_dur_m(n, dat=False):
    return _de_one(dat) + " Minute" if n == 1 else de_cardinal(n) + " Minuten"


def _de_dur_h(n, dat=False):
    return _de_one(dat) + " Stunde" if n == 1 else de_cardinal(n) + " Stunden"


def _de_temp(t):
    word = de_ein(abs(t)) + " Grad"
    return ("minus " + word) if t < 0 else word


def _de_values():
    out = {}
    for h in range(24):
        out["v.hour.%d" % h] = de_ein(h) + " Uhr"
        out["e.hour.%d" % h] = de_ein(h) + " Uhr."
    for d in range(1, 32):
        out["v.ord.%d" % d] = "der " + de_ordinal(d)
    for i, name in enumerate(DE["months"]):
        out["e.month.%d" % (i + 1)] = name + "."
    return out


def _de_durations():
    out = {}
    for s in SECONDS:
        out["e.dur_s.%d" % s] = _de_dur_s(s) + "."
    for m in range(1, 10):
        out["v.dur_m.%d" % m] = _de_dur_m(m)
    for m in range(1, 60):
        out["e.dur_m.%d" % m] = _de_dur_m(m) + "."
        out["e.and_m.%d" % m] = "und " + _de_dur_m(m) + "."
    for s in range(10, 60, 10):
        out["e.and_s.%d" % s] = "und " + _de_dur_s(s) + "."
    for h in range(1, 24):
        out["v.dur_h.%d" % h] = _de_dur_h(h)
    for h in range(1, 25):
        out["e.dur_h.%d" % h] = _de_dur_h(h) + "."
    # Dative after "in" (SleepSet, Snoozed): "in einer Minute"
    out["e.dur_s.1_dat"] = _de_dur_s(1, True) + "."
    out["v.dur_m.1_dat"] = _de_dur_m(1, True)
    out["e.dur_m.1_dat"] = _de_dur_m(1, True) + "."
    out["e.and_m.1_dat"] = "und " + _de_dur_m(1, True) + "."
    out["v.dur_h.1_dat"] = _de_dur_h(1, True)
    out["e.dur_h.1_dat"] = _de_dur_h(1, True) + "."
    return out


def _de_temps():
    return {_temp_key(t): _de_temp(t) + "." for t in TEMPS}


def _de_nums():
    # Bare numbers at the end: minutes of a time ("neunzehn Uhr" + "fünf.") and volume levels.
    return {"e.num.%d" % n: de_cardinal(n) + "." for n in range(60)}


# English ---------------------------------------------------------------------

def _en_plural(n, unit):
    return "%s %s%s" % (en_cardinal(n), unit, "" if n == 1 else "s")


def _en_temp(t):
    word = _en_plural(abs(t), "degree")
    return ("minus " + word) if t < 0 else word


def _en_values():
    out = {}
    for h in range(1, 13):
        out["v.h12.%d" % h] = en_cardinal(h)
    for h in range(24):
        if h == 0:
            text = "midnight."
        elif h == 12:
            text = "noon."
        else:
            text = "%s %s" % (en_cardinal(h % 12 or 12), "a.m." if h < 12 else "p.m.")
        out["e.hour.%d" % h] = text
    for m in range(1, 60):
        word = ("oh " + en_cardinal(m)) if m < 10 else en_cardinal(m)
        out["e.min_am.%d" % m] = word + " a.m."
        out["e.min_pm.%d" % m] = word + " p.m."
    for i, name in enumerate(EN["months"]):
        out["v.month.%d" % (i + 1)] = name
    for d in range(1, 32):
        out["e.ord.%d" % d] = en_ordinal(d) + "."
    return out


def _en_durations():
    out = {}
    for s in SECONDS:
        out["e.dur_s.%d" % s] = _en_plural(s, "second") + "."
    for m in range(1, 10):
        out["v.dur_m.%d" % m] = _en_plural(m, "minute")
    for m in range(1, 60):
        out["e.dur_m.%d" % m] = _en_plural(m, "minute") + "."
        out["e.and_m.%d" % m] = "and " + _en_plural(m, "minute") + "."
    for s in range(10, 60, 10):
        out["e.and_s.%d" % s] = "and " + _en_plural(s, "second") + "."
    for h in range(1, 24):
        out["v.dur_h.%d" % h] = _en_plural(h, "hour")
    for h in range(1, 25):
        out["e.dur_h.%d" % h] = _en_plural(h, "hour") + "."
    return out


def _en_temps():
    return {_temp_key(t): _en_temp(t) + "." for t in TEMPS}


def _en_nums():
    return {"e.num.%d" % n: en_cardinal(n) + "." for n in range(11)}


# Shared structure --------------------------------------------------------------

def _temp_key(t):
    return "e.temp." + ("m%d" % -t if t < 0 else "%d" % t)


def _wx_lead(lang, off, cond):
    tab = DE if lang == "de" else EN
    day, word = tab["wx_day"][off], tab["wx_cond"][cond]
    if lang == "de":
        # "Heute bewölkt, bis zu" / "Heute bis zu" / "Bewölkt, bis zu" / "Bis zu"
        if word:
            head = (day + " " + word) if day else _cap(word)
            return head + ", bis zu"
        return (day + " bis zu") if day else "Bis zu"
    # "Today, cloudy with a high of" / "Today's high is" / "Cloudy with a high of" / "The high is"
    if word:
        return (day + ", " + word if day else _cap(word)) + " with a high of"
    if off in ("today", "tomorrow"):
        return day + "'s high is"
    return (day + ", the high is") if day else "The high is"


def _dur_text(lang, seconds, dat=False):
    """Spoken text of an already rounded duration (whole sentences only); [dat] = after "in"."""
    h, rest = divmod(seconds, 3600)
    m, s = divmod(rest, 60)
    if lang == "de":
        if seconds < 60:
            return _de_dur_s(s, dat)
        if seconds < 600:
            return _de_dur_m(m, dat) + ("" if s == 0 else " und " + _de_dur_s(s))
        if seconds < 3600:
            return _de_dur_m(m, dat)
        return _de_dur_h(h, dat) + ("" if m == 0 else " und " + _de_dur_m(m, dat))
    if seconds < 60:
        return _en_plural(s, "second")
    if seconds < 600:
        return _en_plural(m, "minute") + ("" if s == 0 else " and " + _en_plural(s, "second"))
    if seconds < 3600:
        return _en_plural(m, "minute")
    return _en_plural(h, "hour") + ("" if m == 0 else " and " + _en_plural(m, "minute"))


def phrases(lang):
    """Ordered dict key -> text of every prompt of [lang]."""
    tab = DE if lang == "de" else EN
    out = {}
    out.update(tab["fixed"])
    out.update(tab["leadins"])
    for kind in ALARM_KINDS:
        head = tab["alarm"][kind]
        for w in ALARM_WHEN:
            out["p.%s.%s" % (kind, w)] = head + " " + tab["alarm_when"][w]
        # List of days: "Ich wecke dich" + "montags" + "und freitags" + "um" + time
        out["p.%s.days" % kind] = head + (" on" if lang == "en" else "")
    # Lists run Monday to Sunday: Sunday is never inside, Monday never last.
    for d in WEEKDAYS[:-1]:
        out["v.days.%s" % d] = tab["days_adv"][d]
    for d in WEEKDAYS[1:]:
        out["v.days_and.%s" % d] = tab["and"] + " " + tab["days_adv"][d]
    for off in DATE_OFFSETS:
        for d in WEEKDAYS:
            out["p.date.%s.%s" % (off, d)] = tab["date_lead"][off].format(wd=tab["weekday"][d])
    for off in WX_OFFSETS:
        for c in CONDITIONS:
            out["p.wx.%s.%s" % (off, c)] = _wx_lead(lang, off, c)
    if lang == "de":
        out.update(_de_values())
        out.update(_de_durations())
        out.update(_de_temps())
        out.update(_de_nums())
    else:
        out.update(_en_values())
        out.update(_en_durations())
        out.update(_en_temps())
        out.update(_en_nums())
    lead = tab["leadins"]
    for s in WHOLE_TIMER:
        out["w.timer_set.%d" % s] = "%s %s." % (lead["p.timer_set"], _dur_text(lang, s))
    for s in WHOLE_SLEEP:
        out["w.sleep_set.%d" % s] = "%s %s." % (lead["p.sleep_set"], _dur_text(lang, s, True))
    for m in WHOLE_SNOOZE:
        out["w.snoozed.%d" % m] = "%s %s." % (lead["p.snoozed"], _dur_text(lang, m * 60, True))
    return out


# ------------------------------------------------------------------- lint ----

def lint(lang, table):
    """List of problems (empty = fine)."""
    problems = []
    for key, text in table.items():
        low = text.lower()
        if not KEY_RE.match(key):
            problems.append("%s: bad key" % key)
        for word in BANNED:
            if word in low:
                problems.append("%s: contains '%s': %s" % (key, word, text))
        if re.search(r"[0-9]", text):
            problems.append("%s: digits (write numbers as words): %s" % (key, text))
        if "\t" in text or "\n" in text or text != text.strip() or "  " in text:
            problems.append("%s: whitespace: %r" % (key, text))
        final = key[0] in "swe"
        if final and not re.search(r"[.?!]$", text):
            problems.append("%s: sentence end without punctuation: %s" % (key, text))
        if not final and re.search(r"[.?!]$", text) and not text.endswith(("a.m.", "p.m.")):
            problems.append("%s: lead-in/value ends like a sentence: %s" % (key, text))
        if lang == "de" and re.search(r"(?i)\b(fuer|ueber|moechte|schoen|gruen|laeuft)", text):
            problems.append("%s: umlaut written as digraph: %s" % (key, text))
    if len(table) > MAX_CLIPS[lang]:
        problems.append("%s: %d clips, budget %d" % (lang, len(table), MAX_CLIPS[lang]))
    return problems


def tsv(table):
    return "".join("%s\t%s\n" % (k, v) for k, v in table.items())


def phrase_sha(table):
    return hashlib.sha256(tsv(table).encode("utf-8")).hexdigest()


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--check", action="store_true", help="lint and counts only, write nothing")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "build"))
    args = ap.parse_args(argv)
    bad = 0
    for lang in LANGS:
        table = phrases(lang)
        problems = lint(lang, table)
        for p in problems:
            print("lint: " + p, file=sys.stderr)
        bad += len(problems)
        if not args.check:
            os.makedirs(args.out, exist_ok=True)
            path = os.path.join(args.out, "phrases.%s.tsv" % lang)
            with open(path, "w", encoding="utf-8") as f:
                f.write(tsv(table))
        print("%s: %d prompts (budget %d), phrase sha %s" % (
            lang, len(table), MAX_CLIPS[lang], phrase_sha(table)[:12]))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
