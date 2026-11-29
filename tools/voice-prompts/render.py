#!/usr/bin/env python3
"""Renders Spot Voice's prompt clips: assets/prompts/<lang>/<key>.opus + index.tsv + PROMPTS.lock.

    python3 render.py --backend piper                   # development voices (fast)
    python3 render.py --backend kugel --lang de         # final voice (slow, ~19 GB RAM)
    python3 render.py --backend kugel --dry-run         # test the code path, no model loaded
    python3 render.py --backend kugel --lang de --redo v.at   # new take of a clip that sounds wrong

Synthesis runs in the backend's own venv (workers/*.py). Raw clips are cached under .cache/ by
sha256(text|voice|backend|params), so an interrupted run continues where it stopped. The assets
of a language are only replaced when every clip of it is rendered. Stdlib only (Python 3.9+).
"""
import argparse
import array
import concurrent.futures
import hashlib
import json
import math
import os
import shutil
import subprocess
import sys
import threading
import time
import wave

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import phrases  # noqa: E402

REPO = os.path.normpath(os.path.join(HERE, "..", ".."))
ASSETS = os.path.join(REPO, "apps", "voice", "app", "src", "main", "assets", "prompts")
LOCK = os.path.join(HERE, "PROMPTS.lock")
# Re-rolled clips: {"de": {"v.at": 2}}; take N > 1 changes the seed and the cache key.
TAKES = os.path.join(HERE, "takes.json")
CACHE = os.path.join(HERE, ".cache")
SPOT = os.path.expanduser("~/Spot")

# Only voices whose licence allows shipping the clips in an MIT repo.
ALLOWED_LICENSES = ("CC0-1.0", "PD", "CC-BY-4.0", "CC-BY-3.0", "MIT")

BACKENDS = {
    "piper": {
        "python": os.path.join(SPOT, "piper", ".venv", "bin", "python"),
        "worker": "piper_worker.py",
        "voices": {
            "de": {"name": "de_DE-thorsten-medium", "license": "CC0-1.0", "length_scale": 0.95},
            "en": {"name": "en_US-joe-medium", "license": "CC0-1.0", "length_scale": 1.0,
                   "url": "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/joe/medium/"},
        },
        "dir": os.path.join(SPOT, "piper", "voices"),
    },
    "kugel": {
        "python": os.path.join(SPOT, "kugel", ".venv", "bin", "python"),
        "worker": "kugel_worker.py",
        "model": "kugelaudio/kugelaudio-0-open",
        "hf_home": os.path.join(SPOT, "kugel", "hf"),
        "license": "MIT",
        "license_file": os.path.join(SPOT, "kugel", "src", "LICENSE"),
        "voices": {"de": {"name": "clear"}, "en": {"name": "english_female"}},
        "cfg_scale": 3.0,
    },
}

# Post-processing and encoding (recorded in PROMPTS.lock, part of the encode cache key).
POST = {
    "lead_ms": 20, "tail_ms": 40, "fade_ms": 5, "rms_dbfs": -20.0, "peak_dbfs": -1.0,
    "gate_rel_db": -40.0, "gate_abs_dbfs": -55.0, "window_ms": 5,
    # Sound preset chosen on the Spot ("smart speaker": slim lows, presence, air, light
    # compression, 7 % faster), applied to the raw clip before trimming and normalising.
    "af": "highpass=f=140,equalizer=f=250:t=q:w=1.0:g=-3,equalizer=f=3000:t=q:w=1.2:g=4,"
          "equalizer=f=9000:t=q:w=1.0:g=3,"
          "acompressor=threshold=-20dB:ratio=3:attack=5:release=80:makeup=3dB,atempo=1.07",
}
ENCODE = {"codec": "libopus", "rate": 24000, "bitrate": "20k", "application": "voip", "frame_ms": 20}


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def sha256_text(s):
    return hashlib.sha256(s.encode("utf-8")).hexdigest()


def log(msg):
    print(msg, file=sys.stderr, flush=True)


# ----------------------------------------------------------------- voices ----

class Voice:
    """One backend voice of one language: worker command, cache identity, lock entry."""

    def __init__(self, backend, lang, fake):
        self.backend, self.lang, self.fake = backend, lang, fake
        cfg = BACKENDS[backend]
        v = cfg["voices"][lang]
        self.name = v["name"]
        self.python = cfg["python"]
        self.env = dict(os.environ)
        if backend == "piper":
            model = os.path.join(cfg["dir"], self.name + ".onnx")
            self.model_path = model
            self.license = v["license"]
            conf = self._json(model + ".json")
            inf = conf.get("inference", {})
            self.params = {
                "length_scale": v["length_scale"],
                "noise_scale": inf.get("noise_scale", 0.667),
                "noise_w_scale": inf.get("noise_w", 0.8),
                "sentence_silence": 0.25,
            }
            self.args = ["--model", model, "--length-scale", str(self.params["length_scale"]),
                         "--noise-scale", str(self.params["noise_scale"]),
                         "--noise-w-scale", str(self.params["noise_w_scale"]),
                         "--sentence-silence", str(self.params["sentence_silence"])]
            self.model_name = self.name
        else:
            self.model_path = None
            self.license = cfg["license"]
            self.params = {"cfg_scale": cfg["cfg_scale"], "seed": "sha256(text)", "device": "mps",
                           "dtype": "bfloat16"}
            self.args = ["--model", cfg["model"], "--voice", self.name,
                         "--cfg-scale", str(cfg["cfg_scale"])]
            self.model_name = cfg["model"]
            # Not offline: KugelAudio's processor asks the Hub about its tokenizer repo at load time.
            self.env.update({"HF_HOME": cfg["hf_home"], "HF_HUB_DISABLE_TELEMETRY": "1",
                             "PYTORCH_ENABLE_MPS_FALLBACK": "1", "TOKENIZERS_PARALLELISM": "false"})
        self.model_sha = "fake" if fake else self._model_sha()
        # Identity used in the cache key: voice name + model revision.
        self.identity = "%s@%s" % (self.name, self.model_sha[:16])

    @staticmethod
    def _json(path):
        try:
            with open(path, encoding="utf-8") as f:
                return json.load(f)
        except OSError:
            return {}

    def _model_sha(self):
        if self.backend == "piper":
            if not os.path.isfile(self.model_path):
                return "missing"
            return sha256_file(self.model_path)
        cfg = BACKENDS["kugel"]
        ref = os.path.join(cfg["hf_home"], "hub", "models--" + cfg["model"].replace("/", "--"), "refs", "main")
        try:
            with open(ref, encoding="utf-8") as f:
                return f.read().strip()
        except OSError:
            return "missing"

    def problems(self):
        """Why this voice cannot render (empty = ready); includes the licence gate."""
        out = []
        if self.license not in ALLOWED_LICENSES:
            out.append("licence %s of %s is not allowed (%s)" % (self.license, self.name, ", ".join(ALLOWED_LICENSES)))
        if self.backend == "piper":
            card = os.path.join(os.path.dirname(self.model_path), self.name + ".MODEL_CARD")
            if os.path.isfile(card):
                with open(card, encoding="utf-8") as f:
                    text = f.read()
                if "CC0" not in text and self.license == "CC0-1.0":
                    out.append("model card of %s does not say CC0" % self.name)
            if not os.path.isfile(self.model_path):
                hint = (" (download %s{.onnx,.onnx.json,/MODEL_CARD} from %s)"
                        % (self.name, BACKENDS["piper"]["voices"][self.lang].get("url", "rhasspy/piper-voices")))
                out.append("voice model missing: %s%s" % (self.model_path, hint))
        else:
            lic = BACKENDS["kugel"]["license_file"]
            if os.path.isfile(lic):
                with open(lic, encoding="utf-8") as f:
                    if not f.readline().startswith("MIT"):
                        out.append("KugelAudio LICENSE is no longer MIT, check it")
            if self.model_sha == "missing":
                out.append("model snapshot missing under %s" % BACKENDS["kugel"]["hf_home"])
        if not os.path.isfile(self.python):
            out.append("venv python missing: %s" % self.python)
        return out

    def command(self):
        python = self.python if os.path.isfile(self.python) else sys.executable
        cmd = [python, os.path.join(HERE, "workers", BACKENDS[self.backend]["worker"])] + self.args
        return cmd + (["--fake"] if self.fake else [])

    def cache_key(self, text, take=1):
        params = json.dumps(self.params, sort_keys=True)
        extra = "" if take <= 1 else "|take=%d" % take
        return sha256_text("%s|%s|%s|%s%s" % (text, self.identity, self.backend, params, extra))

    def seed(self, text, take=1):
        return int(sha256_text(text if take <= 1 else "%s#%d" % (text, take))[:8], 16)

    def lock_entry(self, table, clips, total_bytes, takes):
        return {
            "takes": takes,
            "backend": self.backend,
            "voice": self.name,
            "model": self.model_name,
            "model_sha": self.model_sha,
            "license": self.license,
            "params": self.params,
            "post": POST,
            "encode": ENCODE,
            "phrases_sha256": phrases.phrase_sha(table),
            "clips": clips,
            "bytes": total_bytes,
        }


# ------------------------------------------------------------- synthesis ----

class Worker:
    """A backend worker process speaking JSON lines."""

    def __init__(self, voice):
        self.proc = subprocess.Popen(voice.command(), stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                     env=voice.env, text=True, encoding="utf-8", bufsize=1, cwd=HERE)
        ready = self._read()
        if not ready.get("ready"):
            raise RuntimeError("worker did not start: %r" % ready)
        self.info = ready

    def _read(self):
        # Libraries may print to stdout too: skip lines that are not our JSON objects.
        while True:
            line = self.proc.stdout.readline()
            if not line:
                raise RuntimeError("worker exited (code %s)" % self.proc.poll())
            try:
                msg = json.loads(line)
            except ValueError:
                msg = None
            if isinstance(msg, dict):
                return msg
            log("  worker: " + line.rstrip())

    def synth(self, req):
        self.proc.stdin.write(json.dumps(req, ensure_ascii=False) + "\n")
        self.proc.stdin.flush()
        return self._read()

    def close(self):
        try:
            self.proc.stdin.close()
            self.proc.wait(timeout=30)
        except Exception:
            self.proc.kill()


def synthesize(voice, todo, cache_dir, takes):
    """Renders [todo] (list of (key, text, sha)) into cache_dir/<sha>.wav; returns failures."""
    if not todo:
        return []
    os.makedirs(cache_dir, exist_ok=True)
    log("%s/%s: synthesizing %d clips with %s%s" % (voice.lang, voice.backend, len(todo), voice.name,
                                                   " (fake)" if voice.fake else ""))
    t0 = time.time()
    worker = Worker(voice)
    failed = []
    try:
        for i, (key, text, sha) in enumerate(todo):
            part = os.path.join(cache_dir, sha + ".part.wav")       # soundfile needs the .wav suffix
            ans = worker.synth({"id": key, "text": text, "out": part, "seed": voice.seed(text, takes.get(key, 1))})
            if ans.get("ok") and os.path.isfile(part):
                os.replace(part, os.path.join(cache_dir, sha + ".wav"))
            else:
                failed.append(key)
                log("  failed %s: %s" % (key, ans.get("error")))
            done = i + 1
            if done == len(todo) or done % 25 == 0:
                rate = (time.time() - t0) / done
                log("  %d/%d  %.1f s/clip  eta %d min" % (done, len(todo), rate, rate * (len(todo) - done) / 60))
    finally:
        worker.close()
    return failed


# -------------------------------------------------------- post-processing ----

def read_wav(path):
    with wave.open(path, "rb") as w:
        ch, width, sr, n = w.getnchannels(), w.getsampwidth(), w.getframerate(), w.getnframes()
        raw = w.readframes(n)
    if width != 2:
        raise ValueError("%s: only 16-bit WAV is supported" % path)
    a = array.array("h")
    a.frombytes(raw)
    if sys.byteorder == "big":
        a.byteswap()
    if ch > 1:
        a = array.array("h", (sum(a[i:i + ch]) // ch for i in range(0, len(a), ch)))
    return sr, [s / 32768.0 for s in a]


def write_wav(path, sr, samples):
    a = array.array("h", (max(-32768, min(32767, int(round(s * 32767)))) for s in samples))
    if sys.byteorder == "big":
        a.byteswap()
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(a.tobytes())


def process(sr, x, p=POST):
    """Trims silence (at most lead_ms / tail_ms left), fades, normalises RMS and peak."""
    win = max(1, sr * p["window_ms"] // 1000)
    rms = []
    for i in range(0, len(x), win):
        seg = x[i:i + win]
        rms.append(math.sqrt(sum(v * v for v in seg) / len(seg)))
    top = max(rms) if rms else 0.0
    if top <= 0:
        raise ValueError("silent clip")
    gate = max(top * 10 ** (p["gate_rel_db"] / 20), 10 ** (p["gate_abs_dbfs"] / 20))
    loud = [i for i, r in enumerate(rms) if r >= gate]
    start = max(0, loud[0] * win - sr * p["lead_ms"] // 1000)
    end = min(len(x), (loud[-1] + 1) * win + sr * p["tail_ms"] // 1000)
    y = x[start:end]
    fade = max(1, sr * p["fade_ms"] // 1000)
    for i in range(min(fade, len(y))):
        g = i / fade
        y[i] *= g
        y[-1 - i] *= g
    active = [v for i, r in enumerate(rms) if r >= gate for v in x[i * win:(i + 1) * win]]
    level = math.sqrt(sum(v * v for v in active) / len(active))
    gain = 10 ** (p["rms_dbfs"] / 20) / level
    peak = max(abs(v) for v in y)
    gain = min(gain, 10 ** (p["peak_dbfs"] / 20) / peak)
    return [v * gain for v in y]


def encode(src_wav, dst):
    cmd = ["ffmpeg", "-nostdin", "-loglevel", "error", "-y", "-fflags", "+bitexact", "-i", src_wav,
           "-map_metadata", "-1", "-ac", "1", "-ar", str(ENCODE["rate"]), "-c:a", ENCODE["codec"],
           "-b:a", ENCODE["bitrate"], "-application", ENCODE["application"],
           "-frame_duration", str(ENCODE["frame_ms"]), "-flags:a", "+bitexact", "-f", "ogg", dst]
    subprocess.run(cmd, check=True)


def finish_clip(raw_wav, opus_cache):
    """Raw cached WAV -> post-processed Ogg Opus (cached); returns (opus path, ms)."""
    key = sha256_text("%s|%s|%s" % (sha256_file(raw_wav), json.dumps(POST, sort_keys=True),
                                    json.dumps(ENCODE, sort_keys=True)))
    dst = os.path.join(opus_cache, key + ".opus")
    meta = dst + ".ms"
    if os.path.isfile(dst) and os.path.isfile(meta):
        with open(meta) as f:
            return dst, int(f.read().strip())
    # Two clips can share a cache entry: unique temp names, atomic renames.
    tmp = "%s.%d.%d" % (dst, os.getpid(), threading.get_ident())
    src = raw_wav
    if POST.get("af"):
        src = tmp + ".af.wav"
        subprocess.run(["ffmpeg", "-nostdin", "-loglevel", "error", "-y", "-fflags", "+bitexact", "-i", raw_wav,
                        "-map_metadata", "-1", "-af", POST["af"], "-ac", "1", "-c:a", "pcm_s16le",
                        "-flags:a", "+bitexact", src], check=True)
    sr, x = read_wav(src)
    if src != raw_wav:
        os.remove(src)
    y = process(sr, x)
    write_wav(tmp + ".wav", sr, y)
    try:
        encode(tmp + ".wav", tmp + ".part")
        os.replace(tmp + ".part", dst)
    finally:
        if os.path.exists(tmp + ".wav"):
            os.remove(tmp + ".wav")
    ms = int(round(len(y) * 1000.0 / sr))
    with open(tmp + ".ms", "w") as f:
        f.write("%d\n" % ms)
    os.replace(tmp + ".ms", meta)
    return dst, ms


# ------------------------------------------------------------------ main ----

def render_lang(voice, args, out_root, cache_root):
    table = phrases.phrases(voice.lang)
    problems = phrases.lint(voice.lang, table)
    if problems:
        for p in problems:
            log("lint: " + p)
        return False
    keys = list(table)
    if args.keys:
        keys = [k for k in keys if k in args.keys]
    raw_dir = os.path.join(cache_root, "raw", voice.backend)
    takes = load_takes().get(voice.lang, {})
    for k in args.redo:
        if k in table:
            takes[k] = takes.get(k, 1) + 1
    if args.redo and not args.dry_run:
        save_takes(voice.lang, takes)
    shas = {k: voice.cache_key(table[k], takes.get(k, 1)) for k in table}
    todo = [(k, table[k], shas[k]) for k in keys if not os.path.isfile(os.path.join(raw_dir, shas[k] + ".wav"))]
    # Same text, same clip: synthesize once.
    seen, unique = set(), []
    for item in todo:
        if item[2] not in seen:
            seen.add(item[2])
            unique.append(item)
    if args.limit:
        unique = unique[:args.limit]
    log("%s: %d prompts, %d cached, %d to synthesize" % (voice.lang, len(table), len(table) - len(todo), len(unique)))
    failed = synthesize(voice, unique, raw_dir, takes)
    missing = [k for k in table if not os.path.isfile(os.path.join(raw_dir, shas[k] + ".wav"))]
    if missing:
        log("%s: %d clips not rendered yet (%s ...), assets left unchanged" % (voice.lang, len(missing), ", ".join(missing[:5])))
        return not failed and bool(args.limit or args.keys)
    opus_cache = os.path.join(cache_root, "opus")
    os.makedirs(opus_cache, exist_ok=True)
    done = {}
    with concurrent.futures.ThreadPoolExecutor(max_workers=os.cpu_count() or 4) as ex:
        futs = {ex.submit(finish_clip, os.path.join(raw_dir, sha + ".wav"), opus_cache): sha
                for sha in sorted(set(shas.values()))}
        for fut in concurrent.futures.as_completed(futs):
            done[futs[fut]] = fut.result()
    results = {k: done[shas[k]] for k in table}
    write_assets(voice, table, results, out_root, takes)
    report(voice.lang, table, results)
    return True


def write_assets(voice, table, results, out_root, takes):
    """Replaces <out_root>/<lang>/ with the clips and index.tsv, updates the lock next to it."""
    lang_dir = os.path.join(out_root, voice.lang)
    stage = lang_dir + ".new"
    shutil.rmtree(stage, ignore_errors=True)
    os.makedirs(stage)
    lines = ["# key\tms\tsha256\ttext  (generated by tools/voice-prompts/render.py, do not edit)\n"]
    total = 0
    for k, text in table.items():
        src, ms = results[k]
        dst = os.path.join(stage, k + ".opus")
        shutil.copyfile(src, dst)
        total += os.path.getsize(dst)
        lines.append("%s\t%d\t%s\t%s\n" % (k, ms, sha256_file(dst), text))
    with open(os.path.join(stage, "index.tsv"), "w", encoding="utf-8", newline="\n") as f:
        f.writelines(lines)
    shutil.rmtree(lang_dir, ignore_errors=True)
    os.replace(stage, lang_dir)
    lock_path = LOCK if out_root == ASSETS else os.path.join(os.path.dirname(out_root), "PROMPTS.lock")
    lock = {}
    if os.path.isfile(lock_path):
        with open(lock_path, encoding="utf-8") as f:
            lock = json.load(f)
    lock[voice.lang] = voice.lock_entry(table, len(table), total, {k: v for k, v in sorted(takes.items()) if k in table})
    with open(lock_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(lock, f, indent=2, sort_keys=True, ensure_ascii=False)
        f.write("\n")
    log("%s: wrote %d clips (%d KB) to %s, lock %s" % (voice.lang, len(table), total // 1024,
                                                      os.path.relpath(lang_dir, REPO), os.path.relpath(lock_path, REPO)))


def load_takes():
    try:
        with open(TAKES, encoding="utf-8") as f:
            return json.load(f)
    except OSError:
        return {}


def save_takes(lang, takes):
    data = load_takes()
    data[lang] = dict(sorted(takes.items()))
    with open(TAKES, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, sort_keys=True)
        f.write("\n")


def report(lang, table, results):
    """Clips much longer or shorter than their text suggests (a slow model can ramble or cut off)."""
    odd = []
    for k, text in table.items():
        ms = results[k][1]
        expected = 120 + 70 * len(text)              # same rule as pick_takes.py
        if ms > 2.0 * expected + 200 or ms < 0.45 * expected:
            odd.append("%s (%d ms for %d chars)" % (k, ms, len(text)))
    if odd:
        log("%s: %d clips to listen to: %s" % (lang, len(odd), "; ".join(odd[:20])))
        log("%s: python3 tools/voice-prompts/pick_takes.py --backend <backend> --lang %s keeps the best of several takes"
            % (lang, lang))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--backend", choices=sorted(BACKENDS), required=True)
    ap.add_argument("--lang", default="de,en", help="de, en or de,en")
    ap.add_argument("--keys", default="", help="comma-separated keys: synthesize only these (cache only)")
    ap.add_argument("--limit", type=int, default=0, help="synthesize at most N clips this run (cache only)")
    ap.add_argument("--dry-run", action="store_true",
                    help="fake synthesis in the backend's venv; output to build/dry-run, assets untouched")
    ap.add_argument("--out", default=None, help="output folder instead of the app's assets/prompts")
    ap.add_argument("--redo", default="", help="comma-separated keys: render a new take (new seed, kept in takes.json)")
    args = ap.parse_args(argv)
    args.keys = set(k for k in args.keys.split(",") if k)
    args.redo = [k for k in args.redo.split(",") if k]
    langs = [l for l in args.lang.split(",") if l]
    if shutil.which("ffmpeg") is None:
        log("ffmpeg not found (brew install ffmpeg)")
        return 1
    out_root = args.out or (os.path.join(HERE, "build", "dry-run", "prompts") if args.dry_run else ASSETS)
    cache_root = os.path.join(CACHE, "dry-run") if args.dry_run else CACHE
    ok = True
    for lang in langs:
        if lang not in phrases.LANGS:
            log("unknown language %s" % lang)
            return 1
        voice = Voice(args.backend, lang, fake=args.dry_run)
        problems = voice.problems()
        for p in problems:
            log("%s/%s: %s" % (lang, args.backend, p))
        if problems and not args.dry_run:
            return 1
        if args.dry_run:
            log("%s/%s: worker %s" % (lang, args.backend, " ".join(voice.command())))
        ok = render_lang(voice, args, out_root, cache_root) and ok
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
