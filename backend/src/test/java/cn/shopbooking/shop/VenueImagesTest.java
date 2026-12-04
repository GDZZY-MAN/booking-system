package cn.shopbooking.shop;

import cn.shopbooking.web.ApiException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VenueImagesTest {
    private static final int LIMIT_KIB = 5 * 1024;

    private byte[] png() throws Exception {
        var image = new BufferedImage(720, 720, BufferedImage.TYPE_INT_RGB);
        var random = new Random(42);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                image.setRGB(x, y, random.nextInt());
            }
        }
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private String dataUrl(byte[] bytes) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
    }

    @Test
    void acceptsAnImageLargerThanTheFormerLimit() throws Exception {
        byte[] bytes = png();
        assertTrue(bytes.length > 400 * 1024);
        assertTrue(bytes.length < LIMIT_KIB * 1024);
        String image = dataUrl(bytes);
        assertEquals(image, VenueImages.image(image, LIMIT_KIB, "场馆封面"));
    }

    @Test
    void enforcesTheDecodedFiveMegabyteBoundary() throws Exception {
        byte[] bytes = Arrays.copyOf(png(), LIMIT_KIB * 1024);
        assertEquals(dataUrl(bytes), VenueImages.image(dataUrl(bytes), LIMIT_KIB, "场馆封面"));
        String tooLarge = dataUrl(Arrays.copyOf(bytes, bytes.length + 1));
        var error = assertThrows(ApiException.class, () -> VenueImages.image(tooLarge, LIMIT_KIB, "场馆封面"));
        assertTrue(error.getMessage().contains("5 MB"));
    }

    @Test
    void keepsTheDefaultCoverAndRejectsInvalidImageData() {
        assertEquals("", VenueImages.image("", LIMIT_KIB, "场馆封面"));
        assertThrows(ApiException.class, () -> VenueImages.image(dataUrl(new byte[20]), LIMIT_KIB, "场馆封面"));
    }
}
