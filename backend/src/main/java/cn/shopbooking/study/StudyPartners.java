package cn.shopbooking.study;

import cn.shopbooking.library.SeatLifecycle;
import cn.shopbooking.social.ReaderSocial;
import cn.shopbooking.web.ApiException;
import cn.shopbooking.web.Inputs;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudyPartners {
    public record Busy(int weekday, int startMinute, int endMinute, String kind, String label) {}
    public record Profile(UUID publicId, String nickname, List<String> goals, List<String> venueSlugs,
                          boolean discoverable, LocalDate weekStart, int dayStart, int dayEnd, List<Busy> busy) {}
    private record Stored(long readerId, UUID publicId, String goals, String venueSlugs, boolean discoverable,
                          LocalDate weekStart, int dayStart, int dayEnd) {}
    public record Candidate(UUID publicId, String nickname, List<String> goals, List<String> reasons,
                            List<TimeWindows.Window> common, UUID chatId, String chatStatus) {}
    private final JdbcClient db;
    private final SeatLifecycle clock;
    private final ReaderSocial social;
    private final cn.shopbooking.booking.MerchantFlow merchantFlow;
    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    public StudyPartners(JdbcClient db, SeatLifecycle clock, ReaderSocial social,cn.shopbooking.booking.MerchantFlow merchantFlow) {
        this.merchantFlow=merchantFlow;
        this.db = db; this.clock = clock; this.social = social;
    }
    public LocalDate week() { return clock.now().atZoneSameInstant(ZONE).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)); }
    private Optional<Stored> stored(long reader) {
        return db.sql("select reader_id, public_id, goals, venue_slugs, discoverable, week_start, day_start, day_end from study_profile where reader_id = ?")
                .param(reader).query(Stored.class).optional();
    }
    static List<String> split(String value) { return value == null || value.isBlank() ? List.of() : List.of(value.split("\\|")); }
    private List<String> clean(List<String> input, int max, int length) {
        if (input == null || input.size() > max) throw ApiException.invalid("请减少学习标签或场馆数量。");
        return input.stream().map(v -> Inputs.required(v, length, "标签").replace('|', ' ')).distinct().toList();
    }
    public Profile profile(long reader) { return profile(reader, week()); }
    public void requireWeek(LocalDate selected) {
        if (selected == null || (!selected.equals(week()) && !selected.equals(week().plusWeeks(1))))
            throw ApiException.invalid("请选择本周或下周。");
    }
    public Profile profile(long reader, LocalDate selected) {
        var p = stored(reader).orElse(new Stored(reader, null, "", "", false, null, 480, 1320));
        var schedule = db.sql("select day_start,day_end from study_week where reader_id=? and week_start=?")
                .params(reader,selected).query((rs,n)->new int[]{rs.getInt(1),rs.getInt(2)}).optional();
        var busy = db.sql("select weekday,start_minute,end_minute,kind,label from study_week_busy where reader_id=? and week_start=? order by weekday,start_minute,id")
                .params(reader,selected).query(Busy.class).list();
        return new Profile(p.publicId(), social.preferences(reader).nickname(), split(p.goals()), split(p.venueSlugs()),
                p.discoverable(), schedule.isPresent()?selected:null, schedule.map(v->v[0]).orElse(480), schedule.map(v->v[1]).orElse(1320), busy);
    }
    @Transactional
    public Profile save(long reader, Profile input) {
        clock.lock();
        String nickname = Inputs.required(input.nickname(),30,"昵称");
        var goals = clean(input.goals(),10,30); var venues = clean(input.venueSlugs(),20,45);
        requireWeek(input.weekStart());
        if (input.dayStart() < 0 || input.dayEnd() > 1440 || input.dayStart() >= input.dayEnd()) throw ApiException.invalid("请检查愿意学习的时间范围。");
        if (input.busy() == null || input.busy().size() > 150) throw ApiException.invalid("课程及私人安排最多150条。");
        for (var b : input.busy()) {
            if (b == null || b.weekday() < 1 || b.weekday() > 7 || b.startMinute() < 0 || b.endMinute() > 1440 || b.startMinute() >= b.endMinute()
                    || !List.of("COURSE","PERSONAL").contains(b.kind() == null ? "" : b.kind()) || b.label() == null || b.label().length() > 80)
                throw ApiException.invalid("请检查每条课程和私人安排的星期、时间与名称。");
        }
        if (input.discoverable() && goals.isEmpty()) throw ApiException.invalid("开启匹配前请至少填写一个学习目标。");
        db.sql("""
            insert into study_profile(reader_id,public_id,goals,venue_slugs,discoverable,week_start,day_start,day_end)
            values (?,?,?,?,?,?,?,?) on conflict(reader_id) do update set goals=excluded.goals,venue_slugs=excluded.venue_slugs,
            discoverable=excluded.discoverable,week_start=excluded.week_start,day_start=excluded.day_start,day_end=excluded.day_end
            """).params(reader,UUID.randomUUID(),String.join("|",goals),String.join("|",venues),input.discoverable(),input.weekStart(),input.dayStart(),input.dayEnd()).update();
        social.preferences(reader,new ReaderSocial.Preferences(nickname,social.preferences(reader).chatEnabled()));
        db.sql("insert into study_week(reader_id,week_start,day_start,day_end) values(?,?,?,?) on conflict(reader_id,week_start) do update set day_start=excluded.day_start,day_end=excluded.day_end")
                .params(reader,input.weekStart(),input.dayStart(),input.dayEnd()).update();
        db.sql("delete from study_week_busy where reader_id=? and week_start=?").params(reader,input.weekStart()).update();
        for (var b : input.busy()) db.sql("insert into study_week_busy(reader_id,week_start,weekday,start_minute,end_minute,kind,label) values(?,?,?,?,?,?,?)")
                .params(reader,input.weekStart(),b.weekday(),b.startMinute(),b.endMinute(),b.kind(),b.label().strip()).update();
        // A profile revision invalidates every outstanding consent, including ones in another group.
        var groups = db.sql("select g.id from study_group g join study_group_member m on m.group_id=g.id where m.reader_id=? and m.state='JOINED' and g.state in ('DRAFT','CONFIRMING') and g.schedule_week=?")
                .params(reader,input.weekStart()).query(UUID.class).list();
        for (var id : groups) StudyGroups.invalidate(db,id,"成员更新了课表或空档，请重新选择方案。");
        if (!input.discoverable()) db.sql("update reader_chat set status='DISABLED',resolution_reason='RECIPIENT_DISABLED' where context='STUDY' and recipient_id=? and status='PENDING'")
                .param(reader).update();
        return profile(reader,input.weekStart());
    }
    public List<TimeWindows.Window> free(long reader) { return free(reader,week(),null); }
    public List<TimeWindows.Window> free(long reader,LocalDate selected,UUID excludingGroup) {
        var p = profile(reader,selected);
        if (!selected.equals(p.weekStart()) || !enabled(reader)) return List.of();
        var result = new ArrayList<TimeWindows.Window>();
        for (int d=0; d<7; d++) {
            var midnight = selected.plusDays(d).atStartOfDay(ZONE).toOffsetDateTime();
            var start = midnight.plusMinutes(p.dayStart()); var end = midnight.plusMinutes(p.dayEnd());
            if (start.isBefore(clock.now())) start=clock.now();
            if (start.isBefore(end)) result.add(new TimeWindows.Window(start,end));
        }
        return TimeWindows.subtract(result,occupied(reader,selected,excludingGroup,true));
    }
    // A timetable is advisory for public recruitment. Actual commitments remain exclusive.
    public List<TimeWindows.Window> recruitmentFree(long reader,LocalDate selected,UUID excludingGroup) {
        if(!enabled(reader))return List.of();
        var start=selected.atStartOfDay(ZONE).toOffsetDateTime();var end=selected.plusWeeks(1).atStartOfDay(ZONE).toOffsetDateTime();
        if(start.isBefore(clock.now()))start=clock.now();
        if(!start.isBefore(end))return List.of();
        return TimeWindows.subtract(List.of(new TimeWindows.Window(start,end)),occupied(reader,selected,excludingGroup,false));
    }
    public List<String> recruitmentWarnings(long reader,OffsetDateTime start,OffsetDateTime end) {
        var selected=start.atZoneSameInstant(ZONE).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var p=profile(reader,selected);var warnings=new ArrayList<String>();
        if(!selected.equals(p.weekStart()))warnings.add("活动所在周的课表尚未确认，请自行核对时间；不影响发布或参加。");
        for(var b:p.busy()) if("COURSE".equals(b.kind())) {
            var midnight=selected.plusDays(b.weekday()-1).atStartOfDay(ZONE).toOffsetDateTime();
            if(start.isBefore(midnight.plusMinutes(b.endMinute()+15)) && end.isAfter(midnight.plusMinutes(b.startMinute()-15))) {
                warnings.add("活动时间与已录入课程或课前后15分钟重叠，请自行确认能否参加；仍可继续。");break;
            }
        }
        if(selected.equals(p.weekStart()) && (!start.atZoneSameInstant(ZONE).toLocalDate().equals(end.atZoneSameInstant(ZONE).toLocalDate()) || start.atZoneSameInstant(ZONE).toLocalTime().toSecondOfDay()/60<p.dayStart() || end.atZoneSameInstant(ZONE).toLocalTime().toSecondOfDay()/60>p.dayEnd()))
            warnings.add("活动超出你设置的常用可用时间，请自行确认；仍可继续。");
        return warnings;
    }
    private List<TimeWindows.Window> occupied(long reader,LocalDate selected,UUID excludingGroup,boolean includeCourses) {
        var p=profile(reader,selected);var busy=new ArrayList<TimeWindows.Window>();
        for (var b:p.busy()) {
            if(!includeCourses && "COURSE".equals(b.kind()))continue;
            var midnight=selected.plusDays(b.weekday()-1).atStartOfDay(ZONE).toOffsetDateTime();
            int buffer="COURSE".equals(b.kind())?15:0;
            busy.add(new TimeWindows.Window(midnight.plusMinutes(b.startMinute()-buffer),midnight.plusMinutes(b.endMinute()+buffer)));
        }
        busy.addAll(db.sql("select starts_at,ends_at from seat_reservation where reader_id=? and status in ('RESERVED','ACTIVE') and (?::uuid is null or group_id is distinct from ?::uuid)")
                .params(reader,excludingGroup,excludingGroup).query(TimeWindows.Window.class).list());
        busy.addAll(merchantFlow.busyForReader(reader));
        busy.addAll(db.sql("""
                select g.activity_start as starts_at,g.activity_end as ends_at from study_group g
                join study_group_member m on m.group_id=g.id
                where m.reader_id=? and m.state='JOINED' and g.activity_state='CONFIRMED'
                and (?::uuid is null or g.id<>?::uuid)
                """).params(reader,excludingGroup,excludingGroup).query(TimeWindows.Window.class).list());
        return busy;
    }
    public boolean enabled(long reader) { return db.sql("select exists(select 1 from reader_account where id=? and enabled)").param(reader).query(Boolean.class).single(); }
    public boolean blocked(long a,long b) { return db.sql("select exists(select 1 from reader_block where (blocker_id=? and blocked_id=?) or (blocker_id=? and blocked_id=?))").params(a,b,b,a).query(Boolean.class).single(); }
    public long reader(UUID publicId) { return db.sql("select reader_id from study_profile where public_id=?").param(publicId).query(Long.class).optional().orElseThrow(()->ApiException.missing("学习资料不存在。")); }
    public void ensureProfile(long reader) {
        db.sql("insert into study_profile(reader_id,public_id) values(?,?) on conflict(reader_id) do nothing").params(reader,UUID.randomUUID()).update();
    }
    public UUID publicId(long reader) { return stored(reader).map(Stored::publicId).orElse(null); }
    public List<Candidate> candidates(long reader) {
        var me=profile(reader); var own=free(reader);
        if (!me.discoverable() || own.isEmpty()) return List.of();
        var ids=db.sql("select p.reader_id from study_profile p join reader_account a on a.id=p.reader_id where p.discoverable and exists(select 1 from study_week w where w.reader_id=p.reader_id and w.week_start=?) and a.enabled and p.reader_id<>? order by p.reader_id")
                .params(week(),reader).query(Long.class).list();
        var result=new ArrayList<Candidate>();
        for (long other:ids) {
            if (blocked(reader,other) || !social.preferences(other).chatEnabled()) continue;
            var p=profile(other); var shared=me.goals().stream().filter(p.goals()::contains).toList();
            if(shared.isEmpty()) continue;
            var common=TimeWindows.intersect(own,free(other)).stream().filter(w->Duration.between(w.startsAt(),w.endsAt()).toMinutes()>=60).toList();
            if(common.isEmpty()) continue;
            var reasons=new ArrayList<String>(); reasons.add("共同目标："+String.join("、",shared));
            long minutes=common.stream().mapToLong(w->Duration.between(w.startsAt(),w.endsAt()).toMinutes()).sum();
            reasons.add("本周共同空闲 "+minutes+" 分钟");
            long venues=me.venueSlugs().stream().filter(p.venueSlugs()::contains).count(); if(venues>0) reasons.add("共同偏好 "+venues+" 个场馆");
            var chat=db.sql("select id from reader_chat where context='STUDY' and least(sender_id,recipient_id)=? and greatest(sender_id,recipient_id)=?")
                    .params(Math.min(reader,other),Math.max(reader,other)).query(UUID.class).optional();
            String status=chat.map(id->db.sql("select status from reader_chat where id=?").param(id).query(String.class).single()).orElse(null);
            result.add(new Candidate(p.publicId(),p.nickname(),shared,reasons,common,chat.orElse(null),status));
        }
        result.sort(Comparator.<Candidate>comparingInt(c->c.goals().size()).reversed()
            .thenComparing(Comparator.<Candidate>comparingLong(c->c.common().stream().mapToLong(w->Duration.between(w.startsAt(),w.endsAt()).toMinutes()).sum()).reversed())
            .thenComparing(Comparator.<Candidate>comparingInt(c->c.reasons().size()).reversed()).thenComparing(Candidate::publicId));
        return result.stream().limit(30).toList();
    }
    @Transactional
    public UUID invite(long reader,UUID target) {
        clock.lock(); long other=reader(target);
        var candidate=candidates(reader).stream().filter(c->c.publicId().equals(target)).findFirst().orElseThrow(()->ApiException.conflict("MATCH_UNAVAILABLE","对方暂不可匹配，请刷新列表。"));
        if(candidate.chatId()!=null) return candidate.chatId();
        if(db.sql("select count(*) from reader_chat where sender_id=? and created_at>?").params(reader,clock.now().minusHours(1)).query(Integer.class).single()>=5)
            throw new ApiException(429,"TOO_MANY_INVITATIONS","每小时最多发送5次邀请。");
        UUID id=UUID.randomUUID();
        db.sql("insert into reader_chat(id,sender_id,recipient_id,context,status,created_at) values(?,?,?,'STUDY','PENDING',?)").params(id,reader,other,clock.now()).update();
        return id;
    }
}
