"""Dry-run synthesis: a quiet lead, a tone as long as the text would take, a quiet tail.

Exercises the worker protocol, cache, post-processing and encoder without loading a model.
"""
import json
import math
import struct
import sys
import wave


def tone(text, sr):
    lead, tail = int(sr * 0.12), int(sr * 0.2)
    body = int(sr * (0.25 + 0.06 * len(text)))
    freq = 180.0 + (sum(map(ord, text)) % 120)
    out = [0.0] * lead
    for i in range(body):
        env = min(1.0, i / (sr * 0.02), (body - i) / (sr * 0.02))
        out.append(0.3 * env * math.sin(2 * math.pi * freq * i / sr))
    return out + [0.0] * tail


def write(path, samples, sr):
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(b"".join(struct.pack("<h", int(s * 32767)) for s in samples))


def serve(sr):
    print(json.dumps({"ready": True, "sr": sr, "fake": True}), flush=True)
    for line in sys.stdin:
        if not line.strip():
            continue
        req = json.loads(line)
        write(req["out"], tone(req["text"], sr), sr)
        print(json.dumps({"id": req["id"], "ok": True, "sr": sr}), flush=True)
