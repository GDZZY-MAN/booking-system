package cn.shopbooking.shop;

import cn.shopbooking.library.Libraries;
import cn.shopbooking.library.SeatLifecycle;
import cn.shopbooking.library.SeatReservations;
import cn.shopbooking.web.ApiException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformOperations {
    public record Venue(long id, String slug, String name, boolean published, String spaceType, int seatCount) {}
    public record NewVenue(String name, String slug) {}
    private final JdbcClient db;
    private final ShopService shops;
    private final Libraries libraries;
    private final SeatLifecycle lifecycle;
    private final SeatReservations reservations;
    public PlatformOperations(JdbcClient db, ShopService shops, Libraries libraries,
                              SeatLifecycle lifecycle, SeatReservations reservations) {
        this.lifecycle = lifecycle;
        this.reservations = reservations;
        this.db = db; this.shops = shops; this.libraries = libraries;
    }
    public record Cover(String cover) {}
    public Cover cover(long id) {
        requireVenue(id);
        return new Cover(db.sql("select cover from library where shop_id = ?").param(id).query(String.class).single());
    }
    @Transactional
    public Cover saveCover(long id, Cover input) {
        lockEditableVenue(id);
        String cover = VenueImages.image(input.cover(), 5 * 1024, "场馆封面");
        db.sql("update library set cover = ? where shop_id = ?").params(cover, id).update();
        return new Cover(cover);
    }
    public record Summary(int groupsToday, int seatsToday, int openVenues, int closedVenues,
                          List<VenueTask> venueTasks) {}
    public record VenueTask(long id, String name) {}
    public Summary summary(java.time.OffsetDateTime now) {
        var start = now.atZoneSameInstant(java.time.ZoneId.of("Asia/Shanghai")).toLocalDate().atStartOfDay(java.time.ZoneId.of("Asia/Shanghai"));
        var end = start.plusDays(1).toOffsetDateTime();
        var begin = start.toOffsetDateTime();
        int groupsToday = db.sql("select count(*) from study_group where activity_state = 'CONFIRMED' and activity_start >= ? and activity_start < ?")
                .params(begin, end).query(Integer.class).single();
        int seatsToday = db.sql("select count(*) from seat_reservation r join library l on l.shop_id = r.shop_id where l.deleted_at is null and r.status <> 'CANCELLED' and r.starts_at >= ? and r.starts_at < ?")
                .params(begin, end).query(Integer.class).single();
        var venues = venues();
        int open = (int) venues.stream().filter(Venue::published).count();
        var tasks = db.sql("""
                select s.id, s.name from shop s join library l on l.shop_id = s.id left join campus_profile p on p.shop_id = s.id
                where s.resource_kind = 'CAMPUS' and l.deleted_at is null and (coalesce(p.address,'') = '' or coalesce(p.rules,'') = ''
                    or not exists(select 1 from library_seat x where x.shop_id = s.id and x.active)) order by s.id
                """).query(VenueTask.class).list();
        return new Summary(groupsToday, seatsToday, open, venues.size() - open, tasks);
    }
    public void requireVenue(long id) {
        if (!db.sql("select exists(select 1 from shop s join library l on l.shop_id = s.id where s.id = ? and s.resource_kind = 'CAMPUS' and l.deleted_at is null)")
                .param(id).query(Boolean.class).single()) throw ApiException.missing("校园空间不存在。");
    }
    public void lockEditableVenue(long id) {
        lifecycle.lock();
        requireVenue(id);
    }

    @Transactional
    public void archiveVenue(long id) {
        lockEditableVenue(id);
        int count = reservations.unfinishedCount(id);
        if (count > 0) {
            throw ApiException.conflict("VENUE_HAS_RESERVATIONS", "还有 " + count + " 笔未结束预约。请先处理预约或等其结束。");
        }
        db.sql("update library set published = false, deleted_at = ? where shop_id = ?")
                .params(lifecycle.now(), id).update();
    }

    @Transactional
    public void restoreVenue(long id) {
        lifecycle.lock();
        int changed = db.sql("""
                update library l set deleted_at = null, published = false from shop s
                where s.id = l.shop_id and s.resource_kind = 'CAMPUS' and l.shop_id = ? and l.deleted_at is not null
                """).param(id).update();
        if (changed != 1) throw ApiException.missing("回收站中没有这个空间。");
    }

    public List<Venue> venues() { return venues(false); }

    public List<Venue> venues(boolean archived) {
        return db.sql("""
                select s.id, s.slug, s.name, l.published, coalesce(p.space_type, 'LIBRARY') as space_type,
                    (select count(*) from library_seat x where x.shop_id = s.id) as seat_count
                from shop s join library l on l.shop_id = s.id left join campus_profile p on p.shop_id = s.id
                where s.resource_kind = 'CAMPUS' and (l.deleted_at is not null) = ?
                order by l.deleted_at desc nulls last, s.id desc
                """).param(archived).query(Venue.class).list();
    }
    @Transactional
    public ShopService.Shop createVenue(NewVenue input) {
        long id = shops.create(input.name(), input.slug());
        libraries.save(id, new Libraries.Settings(false, 480, 1320, 120));
        return shops.get(id);
    }
}
