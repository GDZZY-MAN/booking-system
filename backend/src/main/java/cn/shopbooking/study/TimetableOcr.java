package cn.shopbooking.study;

import cn.shopbooking.web.ApiException;
import java.util.List;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;

@Service
public class TimetableOcr {
    public record Input(String image) {}
    public record Line(String text,double confidence,List<List<Double>> box) {}
    public record Result(List<Line> lines,List<List<Double>> regions,int width,int height,String warning) {}
    private final RestClient client;
    public TimetableOcr(@Value("${booking.ocr-url:http://127.0.0.1:8091}") String url) {
        var http=java.net.http.HttpClient.newBuilder().version(java.net.http.HttpClient.Version.HTTP_1_1).connectTimeout(java.time.Duration.ofSeconds(3)).build();
        var factory=new JdkClientHttpRequestFactory(http); factory.setReadTimeout(java.time.Duration.ofSeconds(55));
        client=RestClient.builder().baseUrl(URI.create(url).toString()).requestFactory(factory).build();
    }
    public Result recognize(Input input) {
        if(input==null||input.image()==null||input.image().length()>8_000_000||!input.image().matches("(?s)^data:image/(png|jpeg);base64,[A-Za-z0-9+/=\\r\\n]+$"))
            throw ApiException.invalid("请上传不超过5MB的PNG或JPG课表截图。");
        try {return client.post().uri("/recognize").body(input).retrieve().body(Result.class);}
        catch(Exception e) {throw new ApiException(503,"OCR_UNAVAILABLE","课表图片识别暂不可用，请稍后重试，或手动填写本周课程。");}
    }
}
