# Captcha network

Trains the network that `CaptchaSolver` (Java) uses to read the captcha of https://rta.government.bg/services/check-inspection/.
Needs Python 3 with `torch` (CPU is enough), `numpy` and `pillow`; `harvest.py` needs only the standard library plus, for the first
round without a model, `convert` and `tesseract`.

1. `python harvest.py --count 400 [--model model.pt]` - collects captchas into `data/` (at most 1 request per 3 s). Without `--model` it
   solves with ImageMagick + Tesseract, with `--model` with the trained net; a captcha is saved only when the site accepts the answer.
   `fetch_raw.py` downloads raw, unsolved images (label them by hand).
2. `python pack.py --delete` - adds `data/*.jpg` to `captcha_data.npz` (the training data, kept in git) and removes the jpgs.
3. `python train.py --epochs 200` - trains `model.pt` (not in git); prints the accuracy on 10% held-out images (whole captcha right).
4. `python export_java.py` - writes `src/main/resources/captcha/model.bin` and 40 test images in `src/test/resources/captcha/`.
5. `./gradlew test` - `CaptchaSolverTest` checks that the Java code reads the samples.
