#!/usr/bin/env python3
"""Builds apps/voice/app/src/main/assets/artists/seed.txt: well-known music artists for the
spoken-name correction of Spot Voice (ArtistMatcher).

Source: the Wikidata SPARQL endpoint (data CC0). Takes people with a music occupation (born
1925 or later) and groups (founded 1950 or later), both with a Spotify artist ID (P1902) and a
German Wikipedia article, ranked by their number of Wikipedia sitelinks (people and groups
separately), plus artists from Germany, Austria and Switzerland with a lower bar.
Output: one name per line, sorted, deduplicated (case-insensitive), with a header comment.

    python3 tools/artists/fetch_seed.py            # writes the seed file
    python3 tools/artists/fetch_seed.py --dry-run  # prints counts and a sample only
"""

import argparse
import json
import os
import sys
import time
import unicodedata
import urllib.parse
import urllib.request

ENDPOINT = "https://query.wikidata.org/sparql"
USER_AGENT = "SpotVoice/1.1 (https://github.com/Nachtfux/Echo_spot_second_life) fetch_seed.py"
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "apps", "voice", "app", "src", "main", "assets", "artists", "seed.txt")
HEADER = "# Music artist names from Wikidata (CC0), built by tools/artists/fetch_seed.py\n"

# Music occupations (P106) a person needs: singer, musician, rapper, singer-songwriter,
# disc jockey, record producer, songwriter, composer, guitarist, pianist, drummer.
OCCUPATIONS = ["Q177220", "Q639669", "Q2252262", "Q488205", "Q130857", "Q183945", "Q753110",
               "Q36834", "Q855091", "Q486748", "Q386854"]
# Classes (P31) of groups: musical group, rock band, musical duo, boy band, girl group,
# heavy metal band, musical ensemble, band.
GROUP_CLASSES = ["Q215380", "Q5741069", "Q9212979", "Q216337", "Q641066", "Q56816954", "Q2088357", "Q105543609"]
DACH = "wd:Q183 wd:Q40 wd:Q39"  # Germany, Austria, Switzerland

PEOPLE = """
SELECT ?item ?links ?mul ?en ?de WHERE {{
  ?item wdt:P106 wd:{occupation} ; wdt:P1902 ?spotify ; wikibase:sitelinks ?links .
  FILTER(?links >= {min_links})
  ?item wdt:P569 ?born . FILTER(YEAR(?born) >= 1925)
  {extra}
  ?article schema:about ?item ; schema:isPartOf <https://de.wikipedia.org/> .
  OPTIONAL {{ ?item rdfs:label ?mul FILTER(LANG(?mul) = "mul") }}
  OPTIONAL {{ ?item rdfs:label ?en FILTER(LANG(?en) = "en") }}
  OPTIONAL {{ ?item rdfs:label ?de FILTER(LANG(?de) = "de") }}
}}
"""
GROUPS = """
SELECT ?item ?links ?mul ?en ?de WHERE {{
  ?item wdt:P31 wd:{cls} ; wdt:P1902 ?spotify ; wikibase:sitelinks ?links .
  FILTER(?links >= {min_links})
  OPTIONAL {{ ?item wdt:P571 ?founded }} FILTER(!BOUND(?founded) || YEAR(?founded) >= 1950)
  {extra}
  ?article schema:about ?item ; schema:isPartOf <https://de.wikipedia.org/> .
  OPTIONAL {{ ?item rdfs:label ?mul FILTER(LANG(?mul) = "mul") }}
  OPTIONAL {{ ?item rdfs:label ?en FILTER(LANG(?en) = "en") }}
  OPTIONAL {{ ?item rdfs:label ?de FILTER(LANG(?de) = "de") }}
}}
"""
PEOPLE_DACH = "VALUES ?c {{ {dach} }} ?item wdt:P27 ?c .".format(dach=DACH)
GROUPS_DACH = "VALUES ?c {{ {dach} }} ?item wdt:P495 ?c .".format(dach=DACH)


def sparql(query):
    data = urllib.parse.urlencode({"query": query, "format": "json"}).encode()
    req = urllib.request.Request(ENDPOINT, data=data, headers={
        "User-Agent": USER_AGENT,
        "Accept": "application/sparql-results+json",
    })
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=120) as r:
                return json.load(r)["results"]["bindings"]
        except Exception as e:  # network, endpoint timeout or rate limit: retry with a pause
            print("  query failed (%s), retry %d" % (e, attempt + 1), file=sys.stderr)
            time.sleep((30 if "429" in str(e) else 5) * (attempt + 1))
    sys.exit("Wikidata query failed")


def usable(name):
    """Plain artist names only: no disambiguation, mostly Latin letters, not too long."""
    if not name or len(name) > 40 or len(name) < 2:
        return False
    if any(c in name for c in "()[]\\|\""):
        return False
    letters = [c for c in name if c.isalpha()]
    if not letters:
        return False
    latin = sum(1 for c in letters if "LATIN" in unicodedata.name(c, ""))
    return latin >= 0.9 * len(letters)


def collect(min_people, min_groups, people_extra, groups_extra, prefer_de):
    """(people, groups): item id -> (sitelinks, label) each."""
    people = run([PEOPLE.format(occupation=o, min_links=min_people, extra=people_extra) for o in OCCUPATIONS], prefer_de)
    groups = run([GROUPS.format(cls=c, min_links=min_groups, extra=groups_extra) for c in GROUP_CLASSES], prefer_de)
    return people, {k: v for k, v in groups.items() if k not in people}


def run(queries, prefer_de):
    found = {}
    for q in queries:
        rows = sparql(q)
        for row in rows:
            item = row["item"]["value"].rsplit("/", 1)[-1]
            links = int(row["links"]["value"])
            mul, en, de = (row.get(k, {}).get("value") for k in ("mul", "en", "de"))
            label = (de or mul or en) if prefer_de else (en or mul or de)
            if usable(label):
                found[item] = (links, label.strip())
        print("  %4d rows, %5d names" % (len(rows), len(found)), file=sys.stderr)
        time.sleep(3)
    return found


def top(found, n, skip=()):
    """Item ids of the [n] entries with the most sitelinks, leaving out [skip]."""
    ranked = sorted(found.items(), key=lambda kv: (-kv[1][0], kv[1][1]))
    return [k for k, _ in ranked if k not in skip][:n]


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--people", type=int, default=560, help="musicians ranked worldwide")
    ap.add_argument("--groups", type=int, default=420, help="groups ranked worldwide")
    ap.add_argument("--dach-people", type=int, default=300, help="extra musicians from DE/AT/CH")
    ap.add_argument("--dach-groups", type=int, default=220, help="extra groups from DE/AT/CH")
    ap.add_argument("--max", type=int, default=1500, help="names in the file at most")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    # People and groups are ranked separately: bands have fewer sitelinks than people.
    print("Worldwide:", file=sys.stderr)
    people, groups = collect(30, 20, "", "", False)
    chosen = [(people, k) for k in top(people, args.people)] + [(groups, k) for k in top(groups, args.groups)]
    taken = {k for _, k in chosen}
    print("Germany, Austria, Switzerland:", file=sys.stderr)
    dach_people, dach_groups = collect(6, 4, PEOPLE_DACH, GROUPS_DACH, True)
    chosen += [(dach_people, k) for k in top(dach_people, args.dach_people, taken)]
    chosen += [(dach_groups, k) for k in top(dach_groups, args.dach_groups, taken)]

    names = {}
    for found, k in chosen:
        label = found[k][1]
        if len(names) < args.max:
            names.setdefault(label.casefold(), label)
    result = sorted(names.values(), key=lambda s: (s.casefold(), s))
    print("%d names" % len(result), file=sys.stderr)
    if args.dry_run:
        print(" | ".join(result[:80]), file=sys.stderr)
        return
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        f.write(HEADER + "\n".join(result) + "\n")
    print("wrote " + os.path.relpath(OUT, ROOT), file=sys.stderr)


if __name__ == "__main__":
    main()
