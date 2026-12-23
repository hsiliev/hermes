#!/usr/bin/env python3
"""Downloads raw, unsolved captchas to raw/ (one request per --interval seconds). Usage: fetch_raw.py [--count 200]"""
import argparse, hashlib, http.cookiejar, os, sys, time, urllib.request, urllib.error
BASE = "https://rta.government.bg/services/check-inspection/"
HERE = os.path.dirname(os.path.abspath(__file__))
ap = argparse.ArgumentParser(); ap.add_argument("--count", type=int, default=200); ap.add_argument("--interval", type=float, default=3.0)
a = ap.parse_args()
os.makedirs(os.path.join(HERE, "raw"), exist_ok=True)
op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
op.addheaders = [("User-Agent", "Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0")]
try:
    op.open(BASE + "index.html", timeout=30).read()
    n = 0
    while n < a.count:
        time.sleep(a.interval)
        png = op.open(BASE + "checkinsp.php?captcha/inspection=1", timeout=30).read()
        open(os.path.join(HERE, "raw", hashlib.md5(png).hexdigest()[:8] + ".jpg"), "wb").write(png)
        n += 1
        if n % 20 == 0: print("downloaded", n, flush=True)
except (urllib.error.URLError, OSError) as e:
    print("stopping:", e, file=sys.stderr); sys.exit(2)
print("done", n)
