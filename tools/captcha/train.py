#!/usr/bin/env python3
"""Trains the captcha net on data/<text>_<hash>.jpg (made by harvest.py). Usage: train.py [--epochs 300] [--out model.pt]"""
import argparse, glob, os, random, torch, torch.nn.functional as F
from model import Net, to_tensor, pixels_to_tensor, LEN
from pack import load

HERE = os.path.dirname(os.path.abspath(__file__))

def augment(x):
    n = x.shape[0]
    theta = torch.zeros(n, 2, 3)
    s = 1 + (torch.rand(n) - .5) * 0.2
    r = (torch.rand(n) - .5) * 0.15
    theta[:, 0, 0] = s * torch.cos(r); theta[:, 0, 1] = -s * torch.sin(r)
    theta[:, 1, 0] = s * torch.sin(r); theta[:, 1, 1] = s * torch.cos(r)
    theta[:, :, 2] = (torch.rand(n, 2) - .5) * 0.12
    x = F.grid_sample(x, F.affine_grid(theta, x.shape, align_corners=False), padding_mode="border", align_corners=False)
    x = x + torch.randn_like(x) * 0.05
    return x * (1 + (torch.rand(n, 1, 1, 1) - .5) * 0.3)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--epochs", type=int, default=300)
    ap.add_argument("--out", default=os.path.join(HERE, "model.pt"))
    a = ap.parse_args()
    # packed data (pack.py) plus any loose jpgs from harvest.py; the site ignores case, so labels are lower-case
    imgs, labels = load()
    X = [pixels_to_tensor(i) for i in imgs]
    labels = [str(l) for l in labels]
    files = sorted(glob.glob(os.path.join(HERE, "data", "*.jpg")))
    X += [to_tensor(open(f, "rb").read()) for f in files]
    labels += [os.path.basename(f).split("_")[0].lower() for f in files]
    alphabet = sorted(set("".join(labels)))
    # also keep every character the captcha may use, so the net is not blind to ones not seen yet
    alphabet = sorted(set(alphabet) | set("abcdefghijklmnopqrstuvwxyz0123456789"))
    X = torch.stack(X)
    Y = torch.tensor([[alphabet.index(c) for c in l] for l in labels])
    idx = list(range(len(labels))); random.Random(1).shuffle(idx)
    nval = max(1, len(idx) // 10)
    val, tr = idx[:nval], idx[nval:]
    print(f"{len(labels)} samples, {len(tr)} train, {len(val)} validation, alphabet {''.join(alphabet)}")
    net = Net(len(alphabet)); opt = torch.optim.AdamW(net.parameters(), 2e-3, weight_decay=1e-3)
    sched = torch.optim.lr_scheduler.OneCycleLR(opt, 4e-3, total_steps=a.epochs * ((len(tr) + 63) // 64))
    best = -1
    for ep in range(a.epochs):
        net.train(); random.shuffle(tr)
        for i in range(0, len(tr), 64):
            b = tr[i:i + 64]
            loss = F.cross_entropy(net(augment(X[b])).reshape(-1, len(alphabet)), Y[b].reshape(-1))
            opt.zero_grad(); loss.backward(); opt.step(); sched.step()
        if ep % 10 == 9 or ep == a.epochs - 1:
            net.eval()
            with torch.no_grad():
                pv = net(X[val]).argmax(-1)
                ptr = net(X[tr]).argmax(-1)
            vacc = (pv == Y[val]).all(1).float().mean().item()
            tacc = (ptr == Y[tr]).all(1).float().mean().item()
            print(f"epoch {ep+1} loss {loss.item():.3f} train {tacc:.1%} validation {vacc:.1%}", flush=True)
            if vacc >= best:
                best = vacc
                torch.save({"state": net.state_dict(), "alphabet": alphabet}, a.out)
    print(f"best validation accuracy (whole captcha): {best:.1%}, saved to {a.out}")

if __name__ == "__main__":
    main()
