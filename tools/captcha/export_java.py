#!/usr/bin/env python3
"""Exports model.pt for the Java app: src/main/resources/captcha/model.bin (batch norm folded into the convolutions)
and a few test images with their labels to src/test/resources/captcha/. Usage: export_java.py [--model model.pt]"""
import argparse, os, struct, torch, numpy as np
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))

def write_utf(f, s):  # Java DataOutput.writeUTF for plain ASCII
    b = s.encode(); f.write(struct.pack(">H", len(b)) + b)

def floats(f, t): f.write(t.detach().cpu().numpy().astype(">f4").tobytes())

def main():
    ap = argparse.ArgumentParser(); ap.add_argument("--model", default=os.path.join(HERE, "model.pt")); a = ap.parse_args()
    ck = torch.load(a.model, map_location="cpu"); sd = ck["state"]; alphabet = "".join(ck["alphabet"])
    out = os.path.join(ROOT, "src/main/resources/captcha"); os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "model.bin"), "wb") as f:
        f.write(struct.pack(">i", 0x43415031)); write_utf(f, alphabet); f.write(struct.pack(">i", 3))
        for i in range(3):
            p = f"features.{i}."
            w, b = sd[p + "0.weight"], sd[p + "0.bias"]
            g, be, m, v = sd[p + "1.weight"], sd[p + "1.bias"], sd[p + "1.running_mean"], sd[p + "1.running_var"]
            k = g / torch.sqrt(v + 1e-5)
            f.write(struct.pack(">ii", w.shape[1], w.shape[0]))
            floats(f, w * k[:, None, None, None]); floats(f, (b - m) * k + be)
        lw, lb = sd["heads.weight"], sd["heads.bias"]
        f.write(struct.pack(">ii", lw.shape[1], lw.shape[0])); floats(f, lw); floats(f, lb)
    print("model.bin", os.path.getsize(os.path.join(out, "model.bin")) // 1024, "KB")
    # test images: the first 40 of the packed data, as lossless png, named <label>_<n>.png
    z = np.load(os.path.join(HERE, "captcha_data.npz")); tdir = os.path.join(ROOT, "src/test/resources/captcha")
    os.makedirs(tdir, exist_ok=True)
    for n in range(40):
        Image.fromarray(z["images"][n]).save(os.path.join(tdir, f"{z['labels'][n]}_{n}.png"))
    print("40 test images in", tdir)

if __name__ == "__main__":
    main()
