package cn.shopbooking.shop;

import cn.shopbooking.web.ApiException;
import cn.shopbooking.web.Inputs;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopService {
    public record Shop(long id, String slug, String name, String description, boolean published, String resourceKind, boolean setupComplete) {}
    public record Details(String name, String description, String slug) { public Details(String name, String description) { this(name, description, null); } }

    private final JdbcClient db;

    public ShopService(JdbcClient db) {
        this.db = db;
    }

    public long create(String name, String slug) {
        String shopName = Inputs.required(name, 80, "空间名称");
        if (slug == null || !slug.matches("[a-z0-9][a-z0-9-]{1,58}[a-z0-9]")) {
            throw ApiException.invalid("预约链接标识须为 3–60 位小写字母、数字或连字符，首尾用字母或数字。");
        }
        return db.sql("insert into shop(name, slug, resource_kind) values (?, ?, 'CAMPUS') returning id")
                .params(shopName, slug).query(Long.class).single();
    }

    public Shop get(long id) {
        return db.sql("select * from shop where id = ?").param(id).query(Shop.class).optional()
                .orElseThrow(() -> ApiException.missing("空间不存在。"));
    }

    // Serialize edits to the shared campus venue record.
    public void lockConfiguration(long id) {
        db.sql("select id from shop where id = ? for no key update").param(id).query(Long.class).single();
    }

    public static ApiException notPublished() {
        return ApiException.missing("这个预约页面尚未发布或已经停用。");
    }

    @Transactional
    public Shop update(long shopId, Details input) {
        String name = Inputs.required(input.name(), 80, "空间名称");
        String description = input.description() == null ? "" : input.description().strip();
        if (description.length() > 500 || description.indexOf(0) >= 0) {
            throw ApiException.invalid("空间介绍限 500 个字符。");
        }
        lockConfiguration(shopId);
        var current = get(shopId);
        String slug = input.slug() == null ? current.slug() : input.slug();
        if (!slug.matches("[a-z0-9][a-z0-9-]{1,58}[a-z0-9]")) throw ApiException.invalid("预约链接标识须为 3–60 位小写字母、数字或连字符。");
        if (current.setupComplete() && !slug.equals(current.slug())) throw ApiException.conflict("LINK_FIXED", "已有预约链接不能修改。");
        db.sql("update shop set name = ?, description = ?, slug = ?, setup_complete = true where id = ?")
                .params(name, description, slug, shopId).update();
        return get(shopId);
    }

}
