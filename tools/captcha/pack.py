#!/usr/bin/env python3
"""Packs data/*.jpg (made by harvest.py) into captcha_data.npz: grayscale pixels (uint8, N x 29 x 54) + lower-case labels.
Images already in the file are skipped (by pixels), so it can be run again after each harvest.
Usage: pack.py [--delete]   (--delete removes the packed jpgs afterwards)"""
import argparse, glob, io, os, numpy as np
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__))
NPZ = os.path.join(HERE, "captcha_data.npz")

def load():
    if not os.path.exists(NPZ):
        return np.zeros((0, 29, 54), np.uint8), np.array([], dtype="U4")
    z = np.load(NPZ); return z["images"], z["labels"]

def main():
    ap = argparse.ArgumentParser(); ap.add_argument("--delete", action="store_true"); a = ap.parse_args()
    imgs, labels = load()
    seen = {im.tobytes() for im in imgs}
    files = sorted(glob.glob(os.path.join(HERE, "data", "*.jpg")))
    new_i, new_l = [], []
    for f in files:
        im = np.asarray(Image.open(f).convert("L"), dtype=np.uint8)
        if im.shape != (29, 54):
            print("skipped (size)", f); continue
        if im.tobytes() in seen: continue
        seen.add(im.tobytes()); new_i.append(im); new_l.append(os.path.basename(f).split("_")[0].lower())
    if new_i:
        imgs = np.concatenate([imgs, np.stack(new_i)]); labels = np.concatenate([labels, np.array(new_l, dtype="U4")])
    np.savez_compressed(NPZ, images=imgs, labels=labels)
    print(f"{len(new_i)} added, {len(imgs)} in total, {os.path.getsize(NPZ)/1024:.0f} KB")
    if a.delete:
        for f in files: os.remove(f)
        print(f"deleted {len(files)} jpgs")

if __name__ == "__main__":
    main()
