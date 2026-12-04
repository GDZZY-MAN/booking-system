package cn.shopbooking.study;

import cn.shopbooking.web.ApiException;
import java.util.List;
import java.net.URI;
import java.time.Duration;
import java.net.http.HttpClient;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;

@Service
public class TimetableOcr {
    private static final int MAX_ENCODED_LENGTH = 8_000_000;
    private static final Pattern IMAGE_DATA_URL =
            Pattern.compile("(?s)^data:image/(png|jpeg);base64,[A-Za-z0-9+/=\\r\\n]+$");

    public record Input(String image) {}
    public record Line(String text, double confidence, List<List<Double>> box) {}
    public record Result(List<Line> lines, List<List<Double>> regions, int width, int height, String warning) {}

    private final RestClient client;

    public TimetableOcr(@Value("${booking.ocr-url:http://127.0.0.1:8091}") String url) {
        var http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(55));
        client = RestClient.builder()
                .baseUrl(URI.create(url).toString())
                .requestFactory(factory)
                .build();
    }

    public Result recognize(Input input) {
        if (input == null || input.image() == null
                || input.image().length() > MAX_ENCODED_LENGTH
                || !IMAGE_DATA_URL.matcher(input.image()).matches()) {
            throw ApiException.invalid("请上传不超过5MB的PNG或JPG课表截图。");
        }
        try {
            return client.post().uri("/recognize").body(input).retrieve().body(Result.class);
        } catch (Exception error) {
            throw new ApiException(503, "OCR_UNAVAILABLE",
                    "课表图片识别暂不可用，请稍后重试，或手动填写本周课程。");
        }
    }
}
