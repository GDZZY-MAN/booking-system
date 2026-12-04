package cn.shopbooking.account;

import cn.shopbooking.web.ApiException;
import cn.shopbooking.web.Inputs;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Locale;

public final class Accounts {
    private Accounts() {}
    public record Viewer(long shopId, Long employeeId, String username, String role, Long readerId,
                         @JsonIgnore long authVersion) {
        public Viewer(long shopId, Long employeeId, String username, String role, Long readerId) {
            this(shopId, employeeId, username, role, readerId, 0);
        }
        public Viewer(long shopId, Long employeeId, String username, String role) {
            this(shopId, employeeId, username, role, null);
        }
    }
    public record Credentials(String username, String password) {}

    static String username(String input) {
        String username = Inputs.required(input, 80, "账号").toLowerCase(Locale.ROOT);
        if (!username.matches("[a-z0-9._@+-]{3,80}")) {
            throw ApiException.invalid("账号使用 3–80 位英文字母、数字或 . _ @ + -。");
        }
        return username;
    }

}
