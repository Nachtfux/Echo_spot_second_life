"""Re-renders prompt clips whose length does not fit their text and keeps the best take.

    python3 tools/voice-prompts/pick_takes.py --backend kugel --lang de [--takes 5] [--keys a,b]

A large voice model sometimes rambles or adds sounds on very short texts ("um", "Noch"). For every
clip whose current take looks odd (or for --keys), this renders takes 1..N (each take has its own
seed and cache entry, so earlier takes cost nothing), measures each post-processed clip and keeps
the take whose length is closest to what the text needs. The choice goes to takes.json; then the
normal render run writes the assets from the cache.
"""
import argparse
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import phrases  # noqa: E402
import render  # noqa: E402


def expected_ms(text):
    """Rough spoken length of a short German/English prompt after trimming."""
    return 120 + 70 * len(text)


def is_odd(text, ms):
    e = expected_ms(text)
    return ms > 2.0 * e + 200 or ms < 0.45 * e


def badness(text, ms):
    e = expected_ms(text)
    return abs(ms - e) / e + (10 if is_odd(text, ms) else 0)


def measure(voice, raw_dir, opus_cache, text, take):
    raw = os.path.join(raw_dir, voice.cache_key(text, take) + ".wav")
    if not os.path.isfile(raw):
        return None
    return render.finish_clip(raw, opus_cache)[1]


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--backend", choices=sorted(render.BACKENDS), required=True)
    ap.add_argument("--lang", required=True, choices=("de", "en"))
    ap.add_argument("--takes", type=int, default=5, help="takes to try per clip (default 5)")
    ap.add_argument("--keys", default="", help="comma-separated keys instead of the odd ones")
    args = ap.parse_args(argv)

    voice = render.Voice(args.backend, args.lang, fake=False)
    table = phrases.phrases(args.lang)
    raw_dir = os.path.join(render.CACHE, "raw", voice.backend)
    opus_cache = os.path.join(render.CACHE, "opus")
    os.makedirs(opus_cache, exist_ok=True)
    takes = render.load_takes().get(args.lang, {})

    if args.keys:
        cand = [k for k in args.keys.split(",") if k in table]
    else:
        cand = []
        for k, text in table.items():
            ms = measure(voice, raw_dir, opus_cache, text, takes.get(k, 1))
            if ms is not None and is_odd(text, ms):
                cand.append(k)
    render.log("%s: %d clips to improve" % (args.lang, len(cand)))

    best = {}
    todo_keys = list(cand)
    for take in range(1, args.takes + 1):
        if not todo_keys:
            break
        todo = [(k, table[k], voice.cache_key(table[k], take)) for k in todo_keys
                if not os.path.isfile(os.path.join(raw_dir, voice.cache_key(table[k], take) + ".wav"))]
        render.synthesize(voice, todo, raw_dir, {k: take for k in todo_keys})
        still = []
        for k in todo_keys:
            ms = measure(voice, raw_dir, opus_cache, table[k], take)
            if ms is None:
                still.append(k)
                continue
            b = badness(table[k], ms)
            if k not in best or b < best[k][0]:
                best[k] = (b, take, ms)
            if best[k][0] > 0.6:                      # not good enough yet: try another take
                still.append(k)
        todo_keys = still

    for k in cand:
        if k not in best:
            continue
        b, take, ms = best[k]
        if take <= 1:
            takes.pop(k, None)
        else:
            takes[k] = take
        render.log("  %-16s take %d  %5d ms  (expected ~%d)%s" % (k, take, ms, expected_ms(table[k]),
                                                                    "  STILL ODD" if is_odd(table[k], ms) else ""))
    render.save_takes(args.lang, takes)
    return render.main(["--backend", args.backend, "--lang", args.lang])


if __name__ == "__main__":
    sys.exit(main())
