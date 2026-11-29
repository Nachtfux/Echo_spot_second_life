"""Piper synthesis worker for render.py (runs in the Piper venv).

Protocol: one JSON request per stdin line {"id", "text", "out"}; one JSON answer per stdout line
{"id", "ok", "sr"} or {"id", "ok": false, "error"}. The first stdout line is {"ready": true, "sr"}.
Writes 16-bit mono WAV files.
"""
import argparse
import json
import os
import sys
import wave

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fake  # noqa: E402  (sibling module, also used by the kugel worker)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--length-scale", type=float, default=1.0)
    ap.add_argument("--noise-scale", type=float, default=None)
    ap.add_argument("--noise-w-scale", type=float, default=None)
    ap.add_argument("--sentence-silence", type=float, default=0.25)
    ap.add_argument("--fake", action="store_true", help="test tones instead of speech (dry run)")
    args = ap.parse_args()

    if args.fake:
        fake.serve(22050)
        return

    from piper import PiperVoice, SynthesisConfig

    voice = PiperVoice.load(args.model)
    cfg = SynthesisConfig(length_scale=args.length_scale, noise_scale=args.noise_scale,
                          noise_w_scale=args.noise_w_scale, normalize_audio=True)
    sr = voice.config.sample_rate
    print(json.dumps({"ready": True, "sr": sr}), flush=True)
    gap = b"\x00\x00" * int(sr * args.sentence_silence)
    for line in sys.stdin:
        if not line.strip():
            continue
        req = json.loads(line)
        try:
            chunks = list(voice.synthesize(req["text"], syn_config=cfg))
            with wave.open(req["out"], "wb") as w:
                w.setnchannels(1)
                w.setsampwidth(2)
                w.setframerate(sr)
                for i, c in enumerate(chunks):
                    if i:
                        w.writeframes(gap)
                    w.writeframes(c.audio_int16_bytes)
            print(json.dumps({"id": req["id"], "ok": True, "sr": sr}), flush=True)
        except Exception as e:  # report and go on with the next clip
            print(json.dumps({"id": req["id"], "ok": False, "error": repr(e)}), flush=True)


if __name__ == "__main__":
    main()
