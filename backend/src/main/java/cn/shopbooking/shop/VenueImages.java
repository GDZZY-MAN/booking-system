package cn.shopbooking.shop;

import cn.shopbooking.web.ApiException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

final class VenueImages {
    private VenueImages() {}
    static String image(String value, int maxKiB, String field) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        int limit = maxKiB * 1024;
        int comma = value.indexOf(',');
        String prefix = comma >= 0 && comma < 24 ? value.substring(0, comma) : "";
        String format = switch (prefix) {
            case "data:image/png;base64" -> "png";
            case "data:image/jpeg;base64" -> "jpeg";
            default -> "";
        };
        String size = maxKiB % 1024 == 0 ? (maxKiB / 1024) + " MB" : maxKiB + " KB";
        String error = field + "须为不超过 " + size + "、长宽各不超过 2400 像素的 JPG 或 PNG 图片。";
        if (format.isEmpty() || value.length() - comma - 1 > ((limit + 2) / 3) * 4) {
            throw ApiException.invalid(error);
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(value.substring(comma + 1));
            if (bytes.length > limit) {
                throw ApiException.invalid(error);
            }
            try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(stream);
                if (!readers.hasNext()) {
                    throw ApiException.invalid(error);
                }
                var reader = readers.next();
                try {
                    reader.setInput(stream, true, true);
                    if (!format.equalsIgnoreCase(reader.getFormatName()) || reader.getWidth(0) > 2400
                            || reader.getHeight(0) > 2400 || reader.read(0) == null) {
                        throw ApiException.invalid(error);
                    }
                } finally {
                    reader.dispose();
                }
            }
            return prefix + "," + Base64.getEncoder().encodeToString(bytes);
        } catch (IOException | IllegalArgumentException invalid) {
            throw ApiException.invalid(error);
        }
    }
}
