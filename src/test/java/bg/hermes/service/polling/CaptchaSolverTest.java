package bg.hermes.service.polling;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaptchaSolverTest {

    @Test
    void readsTheSampleCaptchas() throws Exception {
        CaptchaSolver solver = new CaptchaSolver();
        solver.load();
        assertTrue(solver.isLoaded());

        File[] samples = new File(Objects.requireNonNull(CaptchaSolverTest.class.getResource("/captcha")).toURI()).listFiles(f -> f.getName().endsWith(".png"));
        assertNotNull(samples);
        assertEquals(40, samples.length);
        int right = 0;
        for (File f : samples) {
            String expected = f.getName().split("_")[0];
            if (expected.equals(solver.solve(ImageIO.read(f)))) right++;
        }
        // trained on these, so (nearly) all must be read; the Python model reads all 40
        assertTrue(right >= 39, "read only " + right + " of " + samples.length);
    }

    @Test
    void answersNullForAnImageThatIsNotAPicture() {
        CaptchaSolver solver = new CaptchaSolver();
        solver.load();
        assertNull(solver.solve(new byte[]{1, 2, 3}));
    }
}
