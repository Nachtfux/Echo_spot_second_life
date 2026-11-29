#!/usr/bin/env python3
"""assert.py - reads the EVT lines of Spot Voice for scripts/test-voice.sh.

Spot Voice logs machine-readable lines (tag HeyClaude):  EVT {"t":"decision","sid":3,...}
The shell saves `adb logcat -d -T <device time> -s HeyClaude` to a file; this script parses it.
Run it isolated: python3 -I scripts/test/assert.py <command> ...

  list CASES --suite S [--id ID] [--audio DIR]   ids of the cases of suite S (one per line)
  plan CASES --id ID                             steps of a case for the shell: "<kind>\\t<value>"
  texts CASES                                    "<id>\\t<text>" of the cases with a text (for rendering)
  validate CASES                                 syntax check, prints the number of cases per category
  session LOG --source heard|feed|voice [--state-after yes]
                                                 0 = a session ended (and a DUMP_STATE line followed),
                                                 1 = not yet, 2 = the test audio ended without a session
  state LOG [KEY]                                the last EVT "state" line (JSON) or one of its fields
  said LOG --utter SPEC                          0 = SAY of SPEC finished (speak_done), 1 = not yet
  media DUMPSYS EXPECT                           0 = `dumpsys media_session` matches EXPECT (PLAYING[:text] | PAUSED)
  check LOG --cases CASES --id ID [--source S] [--clock FILE] [--device-ms N] [--media FILE] [--skip media]
                                                 PASS / FAIL line (+ details), exit 0 / 1

Cases file (TSV, UTF-8, "#" = comment): id, text, expected action, expected speech, extra asserts.
  id        <lang>-<category>-<nn>; category picks the suites (timer/alarm -> clock, music/radio -> spotify)
  action    Action.toString() ("Timer(300s)"), glob allowed ("PlaySearch(*queen)"), "|" = alternatives;
            or an outcome: NOT_UNDERSTOOD, FALSE_ALARM, QUIET, NO_COMMAND (any of these three), "-" = NO_COMMAND
  speech    prefix of the spoken Utterance ("TimerSet(seconds=300)") or of prompt keys, "|" = alternatives,
            "-" = nothing spoken (a tone is fine), "*" = not checked
  extras    ";"-separated: pre:<text> (HEARD before the case), sleep:<s>, wait:<s> (media), timer=300±5,
            timer=none, alarm=19:00, alarm=07:30 r=0x1f, alarm=none, ringing=none, media=PLAYING[:text],
            media=PAUSED, volume=+2 | -2 | 7 | 50% | >0, resume=RESUME|KEEP_PAUSED|NEW_PLAYBACK, ok=true|false
"""

import fnmatch
import json
import os
import re
import sys

EVT_RE = re.compile(r"\bEVT (\{.*\})\s*$")
NO_COMMAND = ("FALSE_ALARM", "NOT_UNDERSTOOD", "QUIET")
SUITE_CATEGORIES = {
    "clock": ("timer", "alarm"),
    "spotify": ("music", "radio"),
}
SIDLESS = ("action", "result", "spotify", "radio", "clock", "error", "feed")
KNOWN_EXTRAS = ("pre", "sleep", "wait", "timer", "alarm", "ringing", "media", "volume", "resume", "ok")


# ---------------------------------------------------------------- input ----

def read_lines(path):
    with open(path, encoding="utf-8", errors="replace") as f:
        return [line.rstrip("\r\n") for line in f]


def events(path):
    out = []
    for line in read_lines(path):
        m = EVT_RE.search(line)
        if not m:
            continue
        try:
            e = json.loads(m.group(1))
        except ValueError:
            continue
        if isinstance(e, dict) and "t" in e:
            out.append(e)
    return out


def load_cases(path):
    cases = []
    for n, line in enumerate(read_lines(path), 1):
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        cols = line.split("\t")
        if len(cols) < 4:
            raise SystemExit("%s:%d: need at least 4 tab-separated columns" % (path, n))
        cols += [""] * (5 - len(cols))
        cid, text, action, speak, extras = [c.strip() for c in cols[:5]]
        if not re.match(r"^[a-z]{2}-[a-z]+-\d+$", cid):
            raise SystemExit("%s:%d: bad id %r (want <lang>-<category>-<nn>)" % (path, n, cid))
        if any(c["id"] == cid for c in cases):
            raise SystemExit("%s:%d: duplicate id %s" % (path, n, cid))
        if extras == "-":
            extras = ""
        cases.append({"id": cid, "text": text, "action": action, "speak": speak,
                      "extras": [x.strip() for x in extras.split(";") if x.strip()]})
    return cases


def find_case(cases, cid):
    for c in cases:
        if c["id"] == cid:
            return c
    raise SystemExit("no case %s" % cid)


def category(cid):
    parts = cid.split("-")
    return parts[1] if len(parts) >= 3 else ""


# ------------------------------------------------------------- sessions ----

def find_session(evts, source):
    """(sid, index of its capture_start) of the first capture of [source], else (None, None)."""
    for i, e in enumerate(evts):
        if e["t"] == "capture_start" and (source is None or e.get("source") == source):
            return e.get("sid"), i
    return None, None


def session_events(evts, sid, start):
    """Events of session [sid] up to its resume, plus the sid-less ones in between (executor, media, clock)."""
    out = []
    for e in evts[start:]:
        s = e.get("sid")
        if s == sid or ("sid" not in e and e["t"] in SIDLESS):
            out.append(e)
        if e["t"] == "resume" and s == sid:
            break
    return out


def session_status(evts, source, state_after=False):
    sid, start = find_session(evts, source)
    if sid is not None:
        for i in range(start, len(evts)):
            e = evts[i]
            if e["t"] == "resume" and e.get("sid") == sid:
                if state_after and not any(x["t"] == "state" for x in evts[i + 1:]):
                    return 1, sid
                return 0, sid
        return 1, sid
    for e in evts:
        if e["t"] == "feed" and (e.get("error") or e.get("state") == "end"):
            return 2, None
    return 1, None


def first(evts, t, **kv):
    for e in evts:
        if e["t"] == t and all(e.get(k) == v for k, v in kv.items()):
            return e
    return None


def states_around(evts, sid):
    """Last EVT state before the session's capture_start, first one after its resume."""
    before = after = None
    phase = 0
    for e in evts:
        if phase == 0 and e["t"] == "capture_start" and e.get("sid") == sid:
            phase = 1
        elif phase == 1 and e["t"] == "resume" and e.get("sid") == sid:
            phase = 2
        elif e["t"] == "state":
            if phase == 0:
                before = e
            elif phase == 2 and after is None:
                after = e
    return before, after


# ---------------------------------------------------------------- media ----

def media_sessions(path):
    """Sessions of `dumpsys media_session`: package, PlaybackState state, metadata description."""
    out = []
    cur = None
    for line in read_lines(path):
        s = line.strip()
        if s.startswith("package="):
            cur = {"pkg": s[len("package="):], "state": None, "desc": ""}
            out.append(cur)
        elif cur is not None:
            m = re.search(r"state=PlaybackState \{state=(\d+)", s)
            if m:
                cur["state"] = int(m.group(1))
            elif s.startswith("metadata:"):
                m = re.search(r"description=(.*)$", s)
                cur["desc"] = m.group(1) if m else ""
    return out


def media_ok(path, expect):
    kind, _, text = expect.partition(":")
    playing = [s for s in media_sessions(path) if s["state"] == 3]
    if kind == "PLAYING":
        if text:
            return any(text.casefold() in s["desc"].casefold() for s in playing)
        return bool(playing)
    if kind in ("PAUSED", "NOT_PLAYING"):
        return not playing
    raise SystemExit("unknown media expectation %s" % expect)


def media_summary(path):
    return ", ".join("%s state=%s '%s'" % (s["pkg"], s["state"], s["desc"]) for s in media_sessions(path)) or "no sessions"


# ---------------------------------------------------------------- clock ----

def bundle(path):
    """`content call ... --method state`: Result: Bundle[{key=value, ...}] -> dict of strings."""
    text = " ".join(read_lines(path))
    m = re.search(r"Bundle\[\{(.*)\}\]", text)
    if not m:
        return {}
    return dict(re.findall(r"(\w+)=([^,}]*)", m.group(1)))


def parse_tol(spec, default_tol):
    m = re.match(r"^(\d+)\s*(?:(?:±|\+-)\s*(\d+))?$", spec)
    if not m:
        raise SystemExit("bad number spec %s" % spec)
    return int(m.group(1)), int(m.group(2)) if m.group(2) else default_tol


# ---------------------------------------------------------------- check ----

def match_action(expected, outcome, action):
    for alt in [a.strip() for a in expected.split("|")]:
        if alt in ("-", "NO_COMMAND"):
            if outcome in NO_COMMAND:
                return True
        elif alt in NO_COMMAND or alt in ("RUN_COMMAND", "LAUNCH"):
            if outcome == alt:
                return True
        elif outcome == "RUN_COMMAND" and action is not None and fnmatch.fnmatchcase(action, alt):
            return True
    return False


def spoken(sess):
    out = []
    for e in sess:
        if e["t"] == "speak":
            for k in ("say", "keys"):
                if e.get(k):
                    out.append(str(e[k]))
    return out


def match_speak(expected, sess):
    said = spoken(sess)
    if expected in ("", "*"):
        return True, said
    if expected == "-":
        return not [e for e in sess if e["t"] == "speak" and e.get("say")], said
    alts = [a.strip() for a in expected.split("|")]
    return any(s.startswith(a) for s in said for a in alts), said


def check(args):
    case = find_case(load_cases(args["cases"]), args["id"])
    evts = events(args["log"])
    source = args.get("source", "heard")
    fails, notes = [], []
    sid, start = find_session(evts, source)
    if sid is None:
        err = [e for e in evts if e["t"] == "feed" and e.get("error")]
        why = err[0]["error"] if err else ("no wake word detected" if source == "voice" else "no session started")
        return report(case, ["%s (source %s)" % (why, source)], notes, None)
    sess = session_events(evts, sid, start)
    heard = first(sess, "heard")
    decision = first(sess, "decision")
    resume = first(sess, "resume", sid=sid)
    result = first(sess, "result")
    if heard is not None:
        notes.append("heard '%s'" % heard.get("text", ""))
    if decision is None:
        return report(case, ["no decision"], notes, heard)
    outcome, action = decision.get("outcome"), decision.get("action")
    notes.append("%s%s" % (outcome, " " + action if action else ""))
    if not match_action(case["action"], outcome, action):
        fails.append("want %s, got %s %s" % (case["action"], outcome, action or ""))
    if outcome == "RUN_COMMAND" and result is None:
        fails.append("no result from the executor")
    if resume is None:
        fails.append("session did not end (no resume)")
    ok_speak, said = match_speak(case["speak"], sess)
    if said:
        notes.append("said " + " / ".join(said))
    if not ok_speak:
        fails.append("speech: want %s, got %s" % (case["speak"], " / ".join(said) or "nothing"))
    for e in sess:
        if e["t"] == "error":
            notes.append("error event: %s" % json.dumps(e, ensure_ascii=False))

    before, after = states_around(evts, sid)
    skip = set(filter(None, args.get("skip", "").split(",")))
    clock_file = args.get("clock")
    clock = bundle(clock_file) if clock_file and os.path.exists(clock_file) else {}
    for x in case["extras"]:
        key, op, val = split_extra(x)
        if key in ("pre", "sleep", "wait", "bug"):
            continue
        if key == "media":
            if "media" in skip:
                notes.append("media check skipped")
            elif not args.get("media") or not os.path.exists(args["media"]):
                fails.append("media: no dumpsys media_session")
            elif not media_ok(args["media"], val):
                fails.append("media: want %s, have %s" % (val, media_summary(args["media"])))
            continue
        if key == "resume":
            got = resume.get("policy") if resume else None
            if got != val:
                fails.append("resume: want %s, got %s" % (val, got))
            continue
        if key == "ok":
            got = result.get("ok") if result else None
            if got is not (val == "true"):
                fails.append("ok: want %s, got %s" % (val, got))
            continue
        if after is None:
            fails.append("%s: no DUMP_STATE after the session" % key)
            continue
        if key in ("timer", "alarm", "ringing") and after.get("clock") is False:
            fails.append("%s: Spot Clock API missing (clock=false)" % key)
            continue
        if key == "timer":
            fails += check_timer(val, after, clock, args.get("device_ms"), notes)
        elif key == "alarm":
            got = after.get("alarm")
            if val == "none":
                if got:
                    fails.append("alarm: want none, got %s" % got)
            elif not got or not (got == val or (" r=" not in val and got.startswith(val + " "))):
                fails.append("alarm: want %s, got %s" % (val, got))
        elif key == "ringing":
            got = after.get("ringing")
            if (val == "none" and got) or (val != "none" and got != val):
                fails.append("ringing: want %s, got %s" % (val, got))
        elif key == "volume":
            fails += check_volume(op, val, before, after)
        else:
            fails.append("unknown extra %s" % x)
    return report(case, fails, notes, heard)


def split_extra(x):
    m = re.match(r"^([a-z_]+)\s*([:=>])\s*(.*)$", x)
    if not m:
        return x, "", ""
    return m.group(1), m.group(2), m.group(3).strip()


def check_timer(val, after, clock, device_ms, notes):
    got = after.get("timer_s")
    if val == "none":
        return ["timer: want none, got %ss" % got] if got else []
    if val == "any":
        return [] if got else ["timer: want a running timer, got none"]
    want, tol = parse_tol(val, 5)
    fails = []
    # The clock knows the duration that was set; the remaining time shrinks while the answer is
    # spoken and the state is read, so it is only a fallback.
    total = clock.get("timer_total_s")
    if total not in (None, ""):
        try:
            if abs(int(total) - want) > tol:
                fails.append("timer: want %d±%d s, clock has %s s" % (want, tol, total))
            return fails
        except ValueError:
            notes.append("clock api: unreadable timer_total_s %s" % total)
    if got is None or abs(got - want) > tol:
        fails.append("timer: want %d±%d s, got %s" % (want, tol, got))
    end = clock.get("timer_end_ms") or clock.get("timer_end") or clock.get("timerEndMs")
    now = clock.get("now_ms") or clock.get("now") or device_ms
    if end and now:
        try:
            notes.append("clock api: timer %.0f s left" % ((int(end) - int(now)) / 1000.0))
        except ValueError:
            notes.append("clock api: unreadable timer end %s" % end)
    return fails


def check_volume(op, val, before, after):
    got, top = after.get("volume"), after.get("vol_max") or 15
    if got is None:
        return ["volume: not in DUMP_STATE"]
    if op == ">":
        return [] if got > int(val) else ["volume: want >%s, got %s" % (val, got)]
    if val.startswith(("+", "-")):
        if before is None or before.get("volume") is None:
            return ["volume: no DUMP_STATE before the session"]
        want = max(0, min(top, before["volume"] + int(val)))
        return [] if got == want else ["volume: want %s (%s%s), got %s" % (want, before["volume"], val, got)]
    if val.endswith("%"):
        want = round(int(val[:-1]) * top / 100.0)
        return [] if abs(got - want) <= 1 else ["volume: want %s (≈%s of %s), got %s" % (want, val, top, got)]
    return [] if got == int(val) else ["volume: want %s, got %s" % (val, got)]


def report(case, fails, notes, heard):
    status = "FAIL" if fails else "PASS"
    print("%s %s  '%s'" % (status, case["id"], case["text"]))
    for f in fails:
        print("     - " + f)
    if notes:
        print("       " + "; ".join(notes))
    return 1 if fails else 0


# --------------------------------------------------------------- commands ----

def plan(cases, cid):
    c = find_case(cases, cid)
    for x in c["extras"]:
        key, _, val = split_extra(x)
        if key in ("pre", "sleep", "wait"):
            print("%s\t%s" % (key, val))
    print("main\t%s" % c["text"])
    needs = {split_extra(x)[0] for x in c["extras"]}
    if "media" in needs:
        for x in c["extras"]:
            key, _, val = split_extra(x)
            if key == "media":
                print("media\t%s" % val)
    if needs & {"timer", "alarm", "ringing"}:
        print("clock\t1")


def list_cases(cases, suite, cid, audio):
    for c in cases:
        if cid and c["id"] != cid:
            continue
        cats = SUITE_CATEGORIES.get(suite)
        if cats and category(c["id"]) not in cats:
            continue
        if suite in ("wav", "wav_wake"):
            name = c["id"] + (".wake.wav" if suite == "wav_wake" else ".wav")
            if not audio or not os.path.isfile(os.path.join(audio, name)):
                continue
        print(c["id"])


def options(argv, flags):
    out, pos, i = {}, [], 0
    while i < len(argv):
        a = argv[i]
        if a.startswith("--"):
            key = a[2:].replace("-", "_")
            if key not in flags:
                raise SystemExit("unknown option %s" % a)
            if i + 1 >= len(argv):
                raise SystemExit("%s needs a value" % a)
            out[key] = argv[i + 1]
            i += 2
        else:
            pos.append(a)
            i += 1
    return out, pos


def main(argv):
    if len(argv) < 2 or argv[1] in ("-h", "--help"):
        print(__doc__)
        return 0
    cmd, rest = argv[1], argv[2:]
    if cmd == "list":
        o, p = options(rest, {"suite", "id", "audio"})
        list_cases(load_cases(p[0]), o.get("suite", "heard"), o.get("id"), o.get("audio"))
        return 0
    if cmd == "plan":
        o, p = options(rest, {"id"})
        plan(load_cases(p[0]), o["id"])
        return 0
    if cmd == "texts":
        # For render-utterances.sh: "id<TAB>text" of every case with a text.
        for c in load_cases(rest[0]):
            if c["text"]:
                print("%s\t%s" % (c["id"], c["text"]))
        return 0
    if cmd == "validate":
        cases = load_cases(rest[0])
        for c in cases:
            for x in c["extras"]:
                key = split_extra(x)[0]
                if key not in KNOWN_EXTRAS:
                    raise SystemExit("%s: unknown extra %r" % (c["id"], x))
        cats = {}
        for c in cases:
            cats[category(c["id"])] = cats.get(category(c["id"]), 0) + 1
        print("%d cases: %s" % (len(cases), ", ".join("%s %d" % kv for kv in sorted(cats.items()))))
        return 0
    if cmd == "session":
        o, p = options(rest, {"source", "state_after"})
        code, sid = session_status(events(p[0]), o.get("source", "heard"), o.get("state_after") == "yes")
        if sid is not None:
            print(sid)
        return code
    if cmd == "state":
        st = [e for e in events(rest[0]) if e["t"] == "state"]
        if not st:
            return 1
        if len(rest) > 1:
            v = st[-1].get(rest[1])
            print("" if v is None else (str(v).lower() if isinstance(v, bool) else v))
        else:
            print(json.dumps(st[-1], ensure_ascii=False))
        return 0
    if cmd == "said":
        o, p = options(rest, {"utter"})
        for e in events(p[0]):
            # The speech area's SAY hook logs {"t":"speak_done","src":"say","ms":..,"first_ms":..}
            # without the utterance; the log window starts right before this SAY.
            if e["t"] == "speak_done" and (e.get("sid") == "say" or e.get("src") == "say") and \
                    e.get("utter", o["utter"]) == o["utter"]:
                first = e.get("first_ms")
                if first is not None:
                    print("first sound after %s ms" % first)
                return 0
            if e["t"] == "error" and e.get("utter") == o["utter"]:
                print(e.get("error", "error"))
                return 2
        return 1
    if cmd == "media":
        return 0 if media_ok(rest[0], rest[1]) else 1
    if cmd == "check":
        o, p = options(rest, {"cases", "id", "source", "clock", "device_ms", "media", "skip"})
        o["log"] = p[0]
        return check(o)
    raise SystemExit("unknown command %s (see --help)" % cmd)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
