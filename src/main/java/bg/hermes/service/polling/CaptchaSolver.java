package bg.hermes.service.polling;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Reads the 4 characters of the technical inspection captcha with a small convolutional network
 * (3 x [conv 3x3, ReLU, max-pool 2x2] and one linear layer with a softmax head per character).
 * It replaces ImageMagick + Tesseract. The weights are in {@code /captcha/model.bin}, made by {@code tools/captcha/export_java.py}
 * from the model trained by {@code tools/captcha/train.py}; the batch norm layers are already folded into the convolutions.
 * Plain Java on purpose: the net is tiny (about 700 000 weights), so no native library is needed.
 */
@Component
public class CaptchaSolver {

    private static final Logger log = LoggerFactory.getLogger(CaptchaSolver.class);
    static final String MODEL_RESOURCE = "/captcha/model.bin";
    private static final int MAGIC = 0x43415031; // "CAP1"
    private static final int IN_W = 64, IN_H = 32, LENGTH = 4;

    private record Conv(int in, int out, float[] weights, float[] bias) {}

    private volatile Conv[] convs;
    private float[] linearWeights;
    private float[] linearBias;
    private String alphabet;

    @PostConstruct
    void load() {
        try (InputStream in = CaptchaSolver.class.getResourceAsStream(MODEL_RESOURCE)) {
            if (in == null) {
                log.warn("Captcha model {} not found: the technical inspection check is off", MODEL_RESOURCE);
                return;
            }
            read(new DataInputStream(new BufferedInputStream(in)));
            log.info("Captcha model loaded ({} characters)", alphabet.length());
        } catch (Exception e) {
            convs = null;
            log.warn("Captcha model could not be loaded: {}", e.getMessage());
        }
    }

    private void read(DataInputStream in) throws IOException {
        if (in.readInt() != MAGIC) throw new IOException("not a captcha model file");
        alphabet = in.readUTF();
        int blocks = in.readInt();
        Conv[] result = new Conv[blocks];
        for (int i = 0; i < blocks; i++) {
            int cin = in.readInt(), cout = in.readInt();
            result[i] = new Conv(cin, cout, floats(in, cout * cin * 9), floats(in, cout));
        }
        int linearIn = in.readInt(), linearOut = in.readInt();
        if (linearOut != LENGTH * alphabet.length()) throw new IOException("model does not fit the alphabet");
        linearWeights = floats(in, linearIn * linearOut);
        linearBias = floats(in, linearOut);
        convs = result;
    }

    private static float[] floats(DataInputStream in, int n) throws IOException {
        float[] a = new float[n];
        for (int i = 0; i < n; i++) a[i] = in.readFloat();
        return a;
    }

    public boolean isLoaded() {
        return convs != null;
    }

    /** The captcha text in lower case (the site ignores case), or null when the image cannot be read. */
    public String solve(byte[] image) {
        if (!isLoaded()) return null;
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(image));
            return img == null ? null : solve(img);
        } catch (Exception e) {
            log.warn("Could not read the captcha image: {}", e.getMessage());
            return null;
        }
    }

    String solve(BufferedImage img) {
        float[] x = preprocess(img);
        int h = IN_H, w = IN_W;
        for (Conv c : convs) {
            x = pool(relu(conv(x, c, h, w)), c.out, h, w);
            h /= 2;
            w /= 2;
        }
        int n = alphabet.length();
        StringBuilder text = new StringBuilder(LENGTH);
        for (int pos = 0; pos < LENGTH; pos++) {
            int best = 0;
            float bestValue = Float.NEGATIVE_INFINITY;
            for (int cls = 0; cls < n; cls++) {
                int o = pos * n + cls;
                float s = linearBias[o];
                int base = o * x.length;
                for (int i = 0; i < x.length; i++) s += linearWeights[base + i] * x[i];
                if (s > bestValue) {
                    bestValue = s;
                    best = cls;
                }
            }
            text.append(alphabet.charAt(best));
        }
        return text.toString();
    }

    /** Grey scale (as PIL's "L"), bilinear resize to 64x32 in two 8-bit passes (as PIL), scaled to 0..1. */
    static float[] preprocess(BufferedImage img) {
        int sw = img.getWidth(), sh = img.getHeight();
        int[][] grey = new int[sh][sw];
        // raw samples, not getRGB: for a grey image getRGB would apply a colour space conversion and change the values
        Raster raster = img.getRaster();
        boolean colour = raster.getNumBands() >= 3;
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                if (colour) {
                    int r = raster.getSample(x, y, 0), g = raster.getSample(x, y, 1), b = raster.getSample(x, y, 2);
                    grey[y][x] = (r * 19595 + g * 38470 + b * 7471 + 0x8000) >> 16;
                } else {
                    grey[y][x] = raster.getSample(x, y, 0);
                }
            }
        }
        int[][] horizontal = new int[sh][IN_W];
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < IN_W; x++) horizontal[y][x] = interpolate(grey[y], x, IN_W);
        }
        float[] out = new float[IN_H * IN_W];
        int[] column = new int[sh];
        for (int x = 0; x < IN_W; x++) {
            for (int y = 0; y < sh; y++) column[y] = horizontal[y][x];
            for (int y = 0; y < IN_H; y++) out[y * IN_W + x] = interpolate(column, y, IN_H) / 255f;
        }
        return out;
    }

    /** One output sample of a bilinear resize of {@code line} to {@code dstSize} samples (pixel centres, edges repeated). */
    private static int interpolate(int[] line, int dst, int dstSize) {
        int srcSize = line.length;
        double center = (dst + 0.5) * srcSize / dstSize - 0.5;
        int left = (int) Math.floor(center);
        double t = center - left;
        int a = line[Math.clamp(left, 0, srcSize - 1)];
        int b = line[Math.clamp(left + 1L, 0, srcSize - 1)];
        return (int) Math.round(a * (1 - t) + b * t);
    }

    private static float[] conv(float[] in, Conv c, int h, int w) {
        float[] out = new float[c.out * h * w];
        for (int o = 0; o < c.out; o++) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float s = c.bias[o];
                    for (int i = 0; i < c.in; i++) {
                        int wb = (o * c.in + i) * 9;
                        int ib = i * h * w;
                        for (int ky = 0; ky < 3; ky++) {
                            int yy = y + ky - 1;
                            if (yy < 0 || yy >= h) continue;
                            for (int kx = 0; kx < 3; kx++) {
                                int xx = x + kx - 1;
                                if (xx < 0 || xx >= w) continue;
                                s += c.weights[wb + ky * 3 + kx] * in[ib + yy * w + xx];
                            }
                        }
                    }
                    out[(o * h + y) * w + x] = s;
                }
            }
        }
        return out;
    }

    private static float[] relu(float[] a) {
        for (int i = 0; i < a.length; i++) if (a[i] < 0) a[i] = 0;
        return a;
    }

    private static float[] pool(float[] in, int channels, int h, int w) {
        int oh = h / 2, ow = w / 2;
        float[] out = new float[channels * oh * ow];
        for (int c = 0; c < channels; c++) {
            for (int y = 0; y < oh; y++) {
                for (int x = 0; x < ow; x++) {
                    int i = (c * h + 2 * y) * w + 2 * x;
                    out[(c * oh + y) * ow + x] = Math.max(Math.max(in[i], in[i + 1]), Math.max(in[i + w], in[i + w + 1]));
                }
            }
        }
        return out;
    }
}
