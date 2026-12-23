#!/usr/bin/env python3
"""Collects labelled captchas from the technical inspection service.

A captcha is solved with the app's own algorithm (ImageMagick -threshold 45% + Tesseract --psm 7). It is posted only when
the answer has 4 characters; if the site does not answer "captchaValid":false the text was right (an unknown plate then gives InspectionNotFoundException) and the image is saved as
data/<text>_<hash>.png. Never more than one request per --interval seconds (3 by default).

Usage: harvest.py [--count N] [--interval 3] [--model model.pt]   (--model: solve with the trained net instead)
Needs `convert` and `tesseract` on PATH (or TESSERACT env var) -- see README.md.
"""
import argparse, hashlib, http.cookiejar, os, re, subprocess, sys, tempfile, time, urllib.request, urllib.parse, urllib.error

BASE = "https://rta.government.bg/services/check-inspection/"
CAPTCHA = BASE + "checkinsp.php?captcha/inspection=1"
POST = BASE + "checkinsp.php"
PLATE = "CA0000AA"  # any plate: the answer to the captcha is what we need, not the plate's data
HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, "data")
TESS = os.environ.get("TESSERACT", "tesseract")

last = 0.0
def throttle(interval):
    global last
    wait = last + interval - time.monotonic()
    if wait > 0:
        time.sleep(wait)
    last = time.monotonic()

def tesseract_solve(png: bytes) -> str:
    with tempfile.TemporaryDirectory() as d:
        raw, clean = os.path.join(d, "r.png"), os.path.join(d, "c.png")
        open(raw, "wb").write(png)
        subprocess.run(["convert", raw, "-threshold", "45%", clean], check=True)
        out = subprocess.run([TESS, clean, "stdout", "-l", "eng", "--psm", "7", "-c",
                              "tessedit_char_whitelist=abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"],
                             capture_output=True, text=True).stdout
        return out.strip()

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--count", type=int, default=100, help="stop after this many saved captchas")
    ap.add_argument("--interval", type=float, default=3.0)
    ap.add_argument("--model")
    a = ap.parse_args()
    solve = tesseract_solve
    if a.model:
        from solver import load_solver
        solve = load_solver(a.model)
    os.makedirs(DATA, exist_ok=True)
    jar = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
    opener.addheaders = [("User-Agent", "Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0")]
    def req(url, data=None):
        throttle(a.interval)
        return opener.open(urllib.request.Request(url, data=data), timeout=30).read()
    saved = tried = ocr_fail = rejected = 0
    try:
        req(BASE + "index.html")
        while saved < a.count:
            png = req(CAPTCHA)
            text = solve(png)
            tried += 1
            if len(text) != 4:
                ocr_fail += 1
                continue
            body = req(POST, urllib.parse.urlencode({"regNum": PLATE, "captcha": text}).encode()).decode("utf-8", "replace")
            if body.strip().startswith("{") and not re.search(r'"captchaValid"\s*:\s*false', body):
                name = f"{text}_{hashlib.md5(png).hexdigest()[:8]}.jpg"
                open(os.path.join(DATA, name), "wb").write(png)
                saved += 1
            else:
                rejected += 1
            if tried % 10 == 0:
                print(f"tried {tried} saved {saved} ocr-not-4-chars {ocr_fail} rejected {rejected}", flush=True)
    except urllib.error.HTTPError as e:
        print("HTTP error, stopping so we do not get blocked:", e.code, file=sys.stderr)
        sys.exit(2)
    except urllib.error.URLError as e:
        print("network error, stopping:", e, file=sys.stderr)
        sys.exit(2)
    print(f"done: tried {tried} saved {saved} ocr-not-4-chars {ocr_fail} rejected {rejected}")

if __name__ == "__main__":
    main()
