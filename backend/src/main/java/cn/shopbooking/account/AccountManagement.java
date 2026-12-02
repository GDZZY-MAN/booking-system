package cn.shopbooking.account;

import cn.shopbooking.web.ApiException;
import cn.shopbooking.web.Inputs;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountManagement {
    public record Row(String username, String role, boolean enabled, String shopName) {}
    public record Page(List<Row> items, long total, int page, int pageSize) {}
    private record State(boolean enabled, long authVersion) {}
    private static final String ACCOUNTS = """
            select a.username, a.role, a.enabled, s.name as shop_name
            from account a join shop s on s.id = a.shop_id
            union all select username, 'READER', enabled, '' from reader_account
            union all select username, 'ADMIN', enabled, '' from platform_admin
            """;
    private final JdbcClient db;
    private final PasswordEncoder encoder;
    public AccountManagement(JdbcClient db, PasswordEncoder encoder) { this.db = db; this.encoder = encoder; }

    private static String role(String value) {
        String role = value == null ? "" : value.toUpperCase(Locale.ROOT);
        if (!List.of("ADMIN", "READER", "OWNER", "EMPLOYEE").contains(role)) throw ApiException.invalid("请选择有效的账号角色。");
        return role;
    }
    private static String table(String role) {
        return switch (role) { case "ADMIN" -> "platform_admin"; case "READER" -> "reader_account"; default -> "account"; };
    }
    // Identifiers only come from the role allowlist; usernames always use bound parameters.
    private static String target(String role) {
        return table(role) + " where username = :username" + (List.of("OWNER", "EMPLOYEE").contains(role) ? " and role = :role" : "");
    }

    public boolean valid(Accounts.Viewer viewer) {
        String role = role(viewer.role());
        return db.sql("select enabled, auth_version from " + target(role)).param("username", viewer.username()).param("role", role)
                .query(State.class).optional().map(s -> s.enabled() && s.authVersion() == viewer.authVersion()).orElse(false);
    }
    static void requireEnabled(boolean enabled) {
        if (!enabled) throw new ApiException(403, "ACCOUNT_DISABLED", "账号已停用，请联系平台管理员。");
    }

    public Page list(String query, String filterRole, Boolean enabled, int page) {
        if (page < 1 || page > 100000 || query.length() > 80) throw ApiException.invalid("请检查搜索条件和页码。");
        String selectedRole = filterRole.isBlank() ? "" : role(filterRole);
        String where = " where strpos(lower(username), lower(:query)) > 0 and (:role = '' or role = :role)"
                + (enabled == null ? "" : " and enabled = :enabled");
        var totalQuery = db.sql("select count(*) from (" + ACCOUNTS + ") accounts" + where)
                .param("query", query.strip()).param("role", selectedRole);
        var rowsQuery = db.sql("select * from (" + ACCOUNTS + ") accounts" + where + " order by role, username limit 20 offset :offset")
                .param("query", query.strip()).param("role", selectedRole).param("offset", (page - 1) * 20);
        if (enabled != null) { totalQuery.param("enabled", enabled); rowsQuery.param("enabled", enabled); }
        return new Page(rowsQuery.query(Row.class).list(), totalQuery.query(Long.class).single(), page, 20);
    }

    private void lock(String role, String username) {
        if (db.sql("select username from " + target(role) + " for update").param("username", username).param("role", role)
                .query(String.class).optional().isEmpty()) throw ApiException.missing("账号不存在。");
    }
    private void event(String actor, String role, String username, String action) {
        db.sql("insert into account_management_event(actor, target_role, target_username, action) values (?, ?, ?, ?)")
                .params(actor, role, username, action).update();
    }
    private static void protectSelf(Accounts.Viewer actor, String role, String username) {
        if ("ADMIN".equals(role) && actor.username().equals(username)) {
            throw ApiException.conflict("SELF_ACCOUNT", "不能在账号列表操作自己，请使用“修改我的密码”。");
        }
    }

    @Transactional
    public void status(Accounts.Viewer actor, String targetRole, String name, Boolean enabled) {
        String role = role(targetRole), username = Accounts.username(name);
        if (enabled == null) throw ApiException.invalid("请选择启用或停用。");
        protectSelf(actor, role, username);
        if ("ADMIN".equals(role)) {
            db.sql("select 1 from pg_advisory_xact_lock(74193052)").query(Integer.class).single();
        }
        lock(role, username);
        if (!enabled && "ADMIN".equals(role) && db.sql("select count(*) from platform_admin where enabled").query(Long.class).single() <= 1) {
            throw ApiException.conflict("LAST_ADMIN", "必须保留至少一个可用管理员账号。");
        }
        int changed = db.sql("update " + table(role) + " set enabled = :enabled, auth_version = auth_version + 1 where username = :username"
                        + (List.of("OWNER", "EMPLOYEE").contains(role) ? " and role = :role" : "") + " and enabled <> :enabled")
                .param("enabled", enabled).param("username", username).param("role", role).update();
        if (changed > 0) event(actor.username(), role, username, enabled ? "ENABLE" : "DISABLE");
    }

    @Transactional
    public void resetPassword(Accounts.Viewer actor, String targetRole, String name, String password) {
        String role = role(targetRole), username = Accounts.username(name);
        protectSelf(actor, role, username);
        String hash = encoder.encode(Inputs.password(password));
        lock(role, username);
        writePassword(role, username, hash);
        event(actor.username(), role, username, "RESET_PASSWORD");
    }

    @Transactional
    public void delete(Accounts.Viewer actor, String targetRole, String name, String confirmation) {
        String role = role(targetRole), username = Accounts.username(name);
        if (!username.equals(confirmation)) throw ApiException.invalid("请输入完整账号名称确认删除。");
        protectSelf(actor, role, username);
        if ("ADMIN".equals(role)) db.sql("select 1 from pg_advisory_xact_lock(74193052)").query(Integer.class).single();
        lock(role, username);
        if ("ADMIN".equals(role) && db.sql("select enabled from platform_admin where username = ?").param(username).query(Boolean.class).single()
                && db.sql("select count(*) from platform_admin where enabled").query(Long.class).single() <= 1)
            throw ApiException.conflict("LAST_ADMIN", "必须保留至少一个可用管理员账号。");
        if ("OWNER".equals(role) && db.sql("select exists(select 1 from account a join shop s on s.id=a.shop_id where a.username=? and s.merchant_state <> 'DELETED')").param(username).query(Boolean.class).single())
            throw ApiException.conflict("ACCOUNT_HAS_SHOP", "请先在商家管理中处理并删除关联店铺，再删除商家账号。");
        try {
            db.sql("delete from " + target(role)).param("username", username).param("role", role).update();
        } catch (org.springframework.dao.DataIntegrityViolationException issue) {
            throw ApiException.conflict("ACCOUNT_HAS_RECORDS", "账号有关联预约、课表或活动等记录，不能直接删除。可先停用账号，保留业务记录。");
        }
        event(actor.username(), role, username, "DELETE");
    }

    private void writePassword(String role, String username, String hash) {
        db.sql("update " + table(role) + " set password_hash = :hash, auth_version = auth_version + 1 where username = :username"
                        + (List.of("OWNER", "EMPLOYEE").contains(role) ? " and role = :role" : ""))
                .param("hash", hash).param("username", username).param("role", role).update();
    }

    @Transactional
    public void changeOwnPassword(Accounts.Viewer actor, String oldPassword, String newPassword) {
        Inputs.password(oldPassword);
        String password = Inputs.password(newPassword);
        lock("ADMIN", actor.username());
        String oldHash = db.sql("select password_hash from platform_admin where username = ?").param(actor.username()).query(String.class).single();
        if (!encoder.matches(oldPassword, oldHash)) throw ApiException.invalid("原密码不正确。");
        if (encoder.matches(password, oldHash)) throw ApiException.invalid("新密码不能与原密码相同。");
        writePassword("ADMIN", actor.username(), encoder.encode(password));
        event(actor.username(), "ADMIN", actor.username(), "CHANGE_PASSWORD");
    }
}
