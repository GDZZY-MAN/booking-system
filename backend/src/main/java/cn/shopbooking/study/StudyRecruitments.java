package cn.shopbooking.study;

import cn.shopbooking.library.SeatLifecycle;
import cn.shopbooking.web.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudyRecruitments {
    public record Input(UUID requestKey,int version,String title,String goal,String description,OffsetDateTime startsAt,OffsetDateTime endsAt,int capacity) {}
    public record Status(int version,boolean open) {}
    public record Card(UUID id,String title,String goal,String description,OffsetDateTime startsAt,OffsetDateTime endsAt,int capacity,int joined,String state,int version,String nickname,boolean owner,String membership,boolean available,boolean scheduleMatches,List<String> scheduleWarnings) {}
    public record Page(List<Card> items,int page,boolean hasMore) {}
    private record Owner(long ownerId,String state) {}
    private final JdbcClient db; private final StudyGroups groups; private final StudyPartners study; private final SeatLifecycle clock;
    public StudyRecruitments(JdbcClient db,StudyGroups groups,StudyPartners study,SeatLifecycle clock) {this.db=db;this.groups=groups;this.study=study;this.clock=clock;}
    static LocalDate week(OffsetDateTime start) {return start.atZoneSameInstant(StudyPartners.ZONE).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));}
    static int duration(OffsetDateTime start,OffsetDateTime end) {
        if(start==null || end==null || start.getSecond()!=0 || end.getSecond()!=0 || start.getNano()!=0 || end.getNano()!=0) throw ApiException.invalid("请选择完整的活动起止时间。");
        long minutes=Duration.between(start,end).toMinutes();
        if(minutes<15 || minutes>480 || !week(start).equals(week(end.minusNanos(1)))) throw ApiException.invalid("活动须为同一周内的15–480分钟。");
        return (int)minutes;
    }
    private Owner owner(UUID id) {return db.sql("select owner_id,state from study_group where id=?").param(id).query(Owner.class).optional().orElseThrow(()->ApiException.missing("小组不存在。"));}
    private void editable(long reader,UUID id) {
        var g=owner(id);
        if(g.ownerId()!=reader) throw new ApiException(403,"FORBIDDEN","仅发起人可调整招募。");
        if(!List.of("DRAFT","CONFIRMING").contains(g.state())) throw ApiException.conflict("GROUP_FINISHED","小组已完成或关闭，不能调整招募。");
        var r=groups.recruitment(id);
        if(r==null || !r.startsAt().isAfter(clock.now())) throw ApiException.invalid("招募不存在或活动已经开始。");
    }
    private StudyGroups.Recruitment validate(long reader,UUID id,Input input) {
        if(input==null) throw ApiException.invalid("请填写招募信息。");
        duration(input.startsAt(),input.endsAt());study.requireWeek(week(input.startsAt()));
        Inputs.required(input.title(),80,"小组名称");Inputs.required(input.goal(),100,"活动目标");
        Inputs.required(input.description(),500,"招募介绍");
        if(input.capacity()<2 || input.capacity()>6) throw ApiException.invalid("小组人数须为2–6人，包含发起人。");
        var r=new StudyGroups.Recruitment(input.description().strip(),input.startsAt(),input.endsAt(),input.capacity(),"OPEN",input.version());
        groups.requireRecruitAvailable(reader,id,r);return r;
    }
    @Transactional
    public StudyGroups.Group publish(long reader,Input input) {
        clock.lock();
        if(input==null || input.requestKey()==null) throw ApiException.invalid("缺少请求标识，请重新提交。");
        Inputs.required(input.title(),80,"小组名称");Inputs.required(input.goal(),100,"活动目标");Inputs.required(input.description(),500,"招募介绍");duration(input.startsAt(),input.endsAt());
        var existing=db.sql("select id from study_group where owner_id=? and request_key=?").params(reader,input.requestKey()).query(UUID.class).optional();
        if(existing.isPresent()) {
            String signature=input.title().strip()+"|"+input.goal().strip()+"|"+input.description().strip()+"|"+input.startsAt().toInstant()+"|"+input.endsAt().toInstant()+"|"+input.capacity();
            String saved=db.sql("select request_payload from study_recruitment where group_id=?").param(existing.get()).query(String.class).optional().orElse("");
            if(!signature.equals(saved)) throw ApiException.conflict("REQUEST_KEY_REUSED","招募内容已变化，请重新提交。");
            return groups.get(reader,existing.get());
        }
        var r=validate(reader,null,input);
        var g=groups.createConfigured(reader,input.title(),null,input.requestKey(),input.goal(),duration(r.startsAt(),r.endsAt()),week(r.startsAt()));
        String signature=input.title().strip()+"|"+input.goal().strip()+"|"+r.description()+"|"+r.startsAt().toInstant()+"|"+r.endsAt().toInstant()+"|"+r.capacity();
        var previous=db.sql("select request_payload from study_recruitment where group_id=?").param(g.id()).query(String.class).optional();
        if(previous.isPresent()) {
            if(!previous.get().equals(signature)) throw ApiException.conflict("REQUEST_KEY_REUSED","招募内容已变化，请重新提交。");
            return groups.get(reader,g.id());
        }
        db.sql("update study_group set kind='PARTNER' where id=?").param(g.id()).update();
        db.sql("insert into study_recruitment(group_id,description,starts_at,ends_at,capacity,published_at,request_payload) values(?,?,?,?,?,?,?)")
            .params(g.id(),r.description(),r.startsAt(),r.endsAt(),r.capacity(),clock.now(),signature).update();
        setTime(g.id(),r,input.goal());return groups.get(reader,g.id());
    }
    private void setTime(UUID id,StudyGroups.Recruitment r,String goal) {
        StudyGroups.invalidate(db,id,"活动时间已更新，请全员重新确认。");
        db.sql("update study_group set activity_state='PROPOSED',activity_version=activity_version+1,activity_start=?,activity_end=?,activity_goal=?,duration_minutes=?,schedule_week=? where id=?")
            .params(r.startsAt(),r.endsAt(),goal.strip(),duration(r.startsAt(),r.endsAt()),week(r.startsAt()),id).update();
        db.sql("update study_group_member set activity_confirmed_version=null,requested=case when state='PENDING' then false else requested end where group_id=?").param(id).update();
    }
    @Transactional
    public StudyGroups.Group update(long reader,UUID id,Input input) {
        clock.lock();editable(reader,id);var old=groups.recruitment(id);
        if(input==null || old.version()!=input.version()) throw ApiException.conflict("RECRUIT_CHANGED","招募已更新，请刷新。");
        var r=validate(reader,id,input);
        int count=db.sql("select count(*) from study_group_member where group_id=? and state='JOINED'").param(id).query(Integer.class).single();
        if(r.capacity()<count) throw ApiException.invalid("人数上限不能小于已加入人数。");
        db.sql("update study_recruitment set description=?,starts_at=?,ends_at=?,capacity=?,version=version+1 where group_id=?")
            .params(r.description(),r.startsAt(),r.endsAt(),r.capacity(),id).update();
        db.sql("update study_group set title=? where id=?").params(input.title().strip(),id).update();
        boolean timeChanged=!old.startsAt().isEqual(r.startsAt()) || !old.endsAt().isEqual(r.endsAt());
        if(timeChanged) setTime(id,r,input.goal());
        else {
            db.sql("update study_group set activity_goal=? where id=?").params(input.goal().strip(),id).update();
            db.sql("update study_group_member set applied_recruit_version=? where group_id=? and state='PENDING' and requested and applied_recruit_version=?").params(old.version()+1,id,old.version()).update();
        }
        // Include pending applicants: none may be approved using an outdated schedule.
        db.sql("insert into study_notification(reader_id,group_id,body,created_at) select reader_id,?, ?,? from study_group_member where group_id=?")
            .params(id,timeChanged?"学习小组招募时间已更新，正式成员需重新确认，申请人需重新申请。":"学习小组招募信息已更新，活动时间及已有确认保留。",clock.now(),id).update();
        return groups.get(reader,id);
    }
    @Transactional
    public StudyGroups.Group status(long reader,UUID id,Status input) {
        clock.lock();editable(reader,id);var r=groups.recruitment(id);
        if(input.version()!=r.version()) throw ApiException.conflict("RECRUIT_CHANGED","招募已更新，请刷新。");
        if(input.open()) groups.requireRecruitAvailable(reader,id,r);
        // Pausing does not invalidate pending applications or time confirmations.
        db.sql("update study_recruitment set state=? where group_id=?").params(input.open()?"OPEN":"PAUSED",id).update();return groups.get(reader,id);
    }
    public Card detail(long reader,UUID id) {
        var g=owner(id);var r=groups.recruitment(id);
        boolean member=db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=?)").params(id,reader).query(Boolean.class).single();
        if(r==null || !study.enabled(g.ownerId()) || (!member && (!"OPEN".equals(r.state()) || !List.of("DRAFT","CONFIRMING").contains(g.state()) || !r.startsAt().isAfter(clock.now())))) throw ApiException.missing("招募已结束或暂停。");
        for(long other:db.sql("select reader_id from study_group_member where group_id=? and state='JOINED'").param(id).query(Long.class).list()) if(reader!=other && study.blocked(reader,other)) throw ApiException.missing("小组不可用。");
        var a=db.sql("select title,activity_goal from study_group where id=?").param(id).query((rs,n)->new String[]{rs.getString(1),rs.getString(2)}).single();
        int count=db.sql("select count(*) from study_group_member where group_id=? and state='JOINED'").param(id).query(Integer.class).single();
        String state=!List.of("DRAFT","CONFIRMING").contains(g.state()) || !r.startsAt().isAfter(clock.now())?"CLOSED":count>=r.capacity()?"FULL":r.state();
        String membership=db.sql("select state from study_group_member where group_id=? and reader_id=?").params(id,reader).query(String.class).optional().orElse("");
        boolean available=TimeWindows.contains(study.recruitmentFree(reader,week(r.startsAt()),id),r.startsAt(),r.endsAt());
        boolean scheduleMatches=TimeWindows.contains(study.free(reader,week(r.startsAt()),id),r.startsAt(),r.endsAt());
        return new Card(id,a[0],a[1],r.description(),r.startsAt(),r.endsAt(),r.capacity(),count,state,r.version(),study.profile(g.ownerId()).nickname(),g.ownerId()==reader,membership,available,scheduleMatches,study.recruitmentWarnings(reader,r.startsAt(),r.endsAt()));
    }
    public Page list(long reader,String query,LocalDate week,boolean available,int page) {
        study.requireWeek(week);int number=Math.max(0,page);String q=query==null?"":query.strip();
        if(q.length()>100) throw ApiException.invalid("搜索内容最多100字。");
        // Pagination follows privacy and availability filtering, so it never leaks hidden totals.
        var ids=db.sql("select r.group_id from study_recruitment r join study_group g on g.id=r.group_id join reader_account a on a.id=g.owner_id where r.state='OPEN' and g.state in ('DRAFT','CONFIRMING') and a.enabled and r.starts_at>? and r.starts_at>=? and r.starts_at<? and (select count(*) from study_group_member m where m.group_id=g.id and m.state='JOINED')<r.capacity and (position(lower(?) in lower(g.title))>0 or position(lower(?) in lower(g.activity_goal))>0) order by r.published_at desc,r.group_id")
            .params(clock.now(),week.atStartOfDay(StudyPartners.ZONE).toOffsetDateTime(),week.plusWeeks(1).atStartOfDay(StudyPartners.ZONE).toOffsetDateTime(),q,q).query(UUID.class).list();
        var cards=new ArrayList<Card>();long skip=(long)number*20;
        for(UUID id:ids) {Card c;try {c=detail(reader,id);}catch(ApiException e){if(e.status()==404)continue;throw e;}
            if(available && !c.scheduleMatches())continue;
            if(skip-->0)continue;cards.add(c);if(cards.size()==21)break;
        }
        return new Page(cards.stream().limit(20).toList(),number,cards.size()>20);
    }

    public record Check(UUID groupId,OffsetDateTime startsAt,OffsetDateTime endsAt) {}
    public record Availability(boolean available,List<String> scheduleWarnings) {}
    public Availability check(long reader,Check input) {
        duration(input.startsAt(),input.endsAt());study.requireWeek(week(input.startsAt()));
        if(input.groupId()!=null)groups.get(reader,input.groupId());
        boolean available=input.startsAt().isAfter(clock.now()) && TimeWindows.contains(study.recruitmentFree(reader,week(input.startsAt()),input.groupId()),input.startsAt(),input.endsAt());
        return new Availability(available,study.recruitmentWarnings(reader,input.startsAt(),input.endsAt()));
    }
}
