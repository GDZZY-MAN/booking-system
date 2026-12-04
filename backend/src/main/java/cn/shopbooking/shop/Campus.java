package cn.shopbooking.shop;

import cn.shopbooking.web.ApiException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class Campus {
    public record Profile(String spaceType, String quietLevel, String address, String rules) {}
    private final JdbcClient db;
    public Campus(JdbcClient db) { this.db = db; }

    public Profile profile(long venue) {
        return db.sql("select space_type, quiet_level, address, rules from campus_profile where shop_id = ?")
                .param(venue).query(Profile.class).optional()
                .orElse(new Profile("LIBRARY", "UNSPECIFIED", "", ""));
    }

    public Profile save(long venue, Profile input) {
        if (!List.of("LIBRARY", "STUDY", "DISCUSSION").contains(input.spaceType() == null ? "" : input.spaceType())
                || !List.of("QUIET", "SOFT", "DISCUSSION", "UNSPECIFIED").contains(input.quietLevel() == null ? "" : input.quietLevel())) {
            throw ApiException.invalid("请选择有效的空间类型和安静程度。");
        }
        String address = input.address() == null ? "" : input.address().strip();
        String rules = input.rules() == null ? "" : input.rules().strip();
        if (address.length() > 180 || rules.length() > 500 || address.indexOf(0) >= 0 || rules.indexOf(0) >= 0) {
            throw ApiException.invalid("地点最多180字，使用规则最多500字。");
        }
        db.sql("""
                insert into campus_profile(shop_id, space_type, category, quiet_level, address, rules) values (?, ?, 'OTHER', ?, ?, ?)
                on conflict(shop_id) do update set space_type = excluded.space_type,
                    quiet_level = excluded.quiet_level, address = excluded.address, rules = excluded.rules
                """).params(venue, input.spaceType(), input.quietLevel(), address, rules).update();
        return profile(venue);
    }
}
