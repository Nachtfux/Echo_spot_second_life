"""KugelAudio synthesis worker for render.py (runs in the KugelAudio venv, ~19 GB RAM on MPS).

Same protocol as piper_worker.py; requests also carry "seed". render.py sets HF_HOME to the
KugelAudio cache and HF_HUB_OFFLINE=1, so nothing is downloaded and ~/.cache is never used.
"""
import argparse
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fake  # noqa: E402

SR = 24000


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--voice", required=True)
    ap.add_argument("--cfg-scale", type=float, default=3.0)
    ap.add_argument("--fake", action="store_true", help="test tones instead of speech (dry run)")
    args = ap.parse_args()

    if args.fake:
        fake.serve(SR)
        return

    import soundfile as sf
    import torch
    from kugelaudio_open import KugelAudioForConditionalGenerationInference, KugelAudioProcessor

    dev = "mps" if torch.backends.mps.is_available() else "cpu"
    dtype = torch.bfloat16 if dev == "mps" else torch.float32
    model = KugelAudioForConditionalGenerationInference.from_pretrained(args.model, torch_dtype=dtype).to(dev)
    model.eval()
    model.model.strip_encoders()
    proc = KugelAudioProcessor.from_pretrained(args.model)
    print(json.dumps({"ready": True, "sr": SR, "device": dev}), flush=True)
    for line in sys.stdin:
        if not line.strip():
            continue
        req = json.loads(line)
        try:
            torch.manual_seed(int(req.get("seed", 0)))
            inp = proc(text=req["text"], voice=args.voice, return_tensors="pt")
            inp = {k: v.to(dev) if isinstance(v, torch.Tensor) else v for k, v in inp.items()}
            with torch.no_grad():
                out = model.generate(**inp, cfg_scale=args.cfg_scale)
            proc.save_audio(out.speech_outputs[0], req["out"])
            data, sr = sf.read(req["out"], dtype="float32", always_2d=False)
            sf.write(req["out"], data, sr, subtype="PCM_16", format="WAV")
            print(json.dumps({"id": req["id"], "ok": True, "sr": sr}), flush=True)
        except Exception as e:
            print(json.dumps({"id": req["id"], "ok": False, "error": repr(e)}), flush=True)


if __name__ == "__main__":
    main()
