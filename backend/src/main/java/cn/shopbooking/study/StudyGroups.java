package cn.shopbooking.study;

import cn.shopbooking.library.*;
import cn.shopbooking.web.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudyGroups {
    public record Group(UUID id,String title,String state,int version,OffsetDateTime expiresAt,String notice,boolean owner,UUID joinToken,List<Member> members,List<TimeWindows.Window> common,List<Assignment> assignments,Activity activity,String kind,Recruitment recruitment,List<String> scheduleWarnings) {}
    public record Recruitment(String description,OffsetDateTime startsAt,OffsetDateTime endsAt,int capacity,String state,int version) {}
    Recruitment recruitment(UUID id) {return db.sql("select description,starts_at,ends_at,capacity,state,version from study_recruitment where group_id=?").param(id).query(Recruitment.class).optional().orElse(null);}
    private void restoreRecruitTime(UUID id) {var r=recruitment(id);if(r!=null) db.sql("update study_group set activity_state='PROPOSED',activity_start=?,activity_end=? where id=? and activity_state='DRAFT' and state in ('DRAFT','CONFIRMING')").params(r.startsAt(),r.endsAt(),id).update();}
    public record Member(UUID publicId,String nickname,String state,boolean mine,boolean confirmed,boolean timetableReady,boolean hasReservation,boolean enabled,boolean requested,boolean timeConfirmed) {}
    public record Activity(String goal,int durationMinutes,LocalDate weekStart,String state,int version,OffsetDateTime startsAt,OffsetDateTime endsAt,boolean conflict) {}
    public record ActivitySettings(int version,String goal,int durationMinutes,LocalDate weekStart) {}
    public record TimeSelection(int version,OffsetDateTime startsAt) {}
    private record ActivityData(String goal,int durationMinutes,LocalDate weekStart,String state,int version,OffsetDateTime startsAt,OffsetDateTime endsAt) {}
    public record Arrangement(UUID id,String title,OffsetDateTime startsAt,OffsetDateTime endsAt,String state,boolean conflict) {}
    private ActivityData activityData(UUID id) {
        return db.sql("select activity_goal as goal,duration_minutes,coalesce(schedule_week,?) as week_start,activity_state as state,activity_version as version,activity_start as starts_at,activity_end as ends_at from study_group where id=?")
                .params(study.week(),id).query(ActivityData.class).single();
    }
    private boolean timeConflict(UUID id,ActivityData a) {
        if(a.startsAt()==null || !a.endsAt().isAfter(clock.now())) return false;
        var people=members(id);
        for(long r:people) {
            for(long other:people) if(r!=other && study.blocked(r,other)) return true;
            if(!TimeWindows.contains(recruitment(id)==null?study.free(r,a.weekStart(),id):study.recruitmentFree(r,a.weekStart(),id),a.startsAt().isBefore(clock.now())?clock.now():a.startsAt(),a.endsAt())) return true;
        }
        return false;
    }
    private static void resetActivity(JdbcClient db,UUID id,boolean includeConfirmed) {
        db.sql("update study_group set activity_state='DRAFT',activity_version=activity_version+1,activity_start=null,activity_end=null where id=? and activity_state "+(includeConfirmed?"in ('DRAFT','PROPOSED','CONFIRMED')":"in ('DRAFT','PROPOSED')")).param(id).update();
        db.sql("update study_group_member set activity_confirmed_version=null where group_id=? and exists(select 1 from study_group where id=? and activity_state='DRAFT')").params(id,id).update();
    }
    public record Assignment(UUID publicId,String nickname,long seatId,String seatLabel,String slug,String venueName,OffsetDateTime startsAt,OffsetDateTime endsAt) {}
    public record Plan(String slug,String venueName,OffsetDateTime startsAt,OffsetDateTime endsAt,List<Long> seatIds,List<String> seatLabels,String placement,int distance) {}
    public record Selection(int version,String slug,OffsetDateTime startsAt,List<Long> seatIds) {}
    public record Version(int version) {}
    public record Notification(long id,UUID groupId,String body,boolean seen,OffsetDateTime createdAt) {}
    private record Row(UUID id,long ownerId,String title,UUID joinToken,String state,int version,OffsetDateTime expiresAt,String notice) {}
    private record SeatRow(long readerId,long shopId,long seatId,OffsetDateTime startsAt,OffsetDateTime endsAt) {}
    private final JdbcClient db; private final SeatLifecycle clock; private final StudyPartners study; private final Libraries libraries; private final SeatReservations reservations;
    public StudyGroups(JdbcClient db,SeatLifecycle clock,StudyPartners study,Libraries libraries,SeatReservations reservations) {this.db=db;this.clock=clock;this.study=study;this.libraries=libraries;this.reservations=reservations;}
    static void invalidate(JdbcClient db,UUID id,String reason) {
        resetActivity(db,id,false);
        invalidateSeats(db,id,reason);
    }
    private static void invalidateSeats(JdbcClient db,UUID id,String reason) {
        db.sql("update study_group set state='DRAFT',version=version+1,expires_at=null,notice=? where id=? and state in ('DRAFT','CONFIRMING')").params(reason,id).update();
        db.sql("update study_group_member set confirmed_version=null where group_id=?").param(id).update();
        db.sql("delete from study_group_seat where group_id=? and exists(select 1 from study_group where id=? and state='DRAFT')").params(id,id).update();
    }
    private Row row(UUID id) {return db.sql("select id,owner_id,title,join_token,state,version,expires_at,notice from study_group where id=?").param(id).query(Row.class).optional().orElseThrow(()->ApiException.missing("小组不存在。"));}
    private void access(long reader,UUID id) {if(!db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=?)").params(id,reader).query(Boolean.class).single()) throw ApiException.missing("小组不存在或你尚未加入。");}
    private List<Long> members(UUID id) {return db.sql("select reader_id from study_group_member where group_id=? and state='JOINED' order by reader_id").param(id).query(Long.class).list();}
    private boolean activeSeat(long reader) {return db.sql("select exists(select 1 from seat_reservation where reader_id=? and status in ('RESERVED','ACTIVE') and ends_at>?)").params(reader,clock.now()).query(Boolean.class).single();}
    private List<TimeWindows.Window> common(UUID id) {
        var a=activityData(id); var people=members(id);
        if(people.size()<2) return List.of();
        List<TimeWindows.Window> result=null;
        for(long r:people) result=result==null?study.free(r,a.weekStart(),id):TimeWindows.intersect(result,study.free(r,a.weekStart(),id));
        return result==null?List.of():result.stream().filter(w->Duration.between(w.startsAt(),w.endsAt()).toMinutes()>=a.durationMinutes()).toList();
    }
    private void notifyMembers(UUID id,String text) {for(long r:members(id)) db.sql("insert into study_notification(reader_id,group_id,body,created_at) values(?,?,?,?)").params(r,id,text,clock.now()).update();}
    private Row editable(long reader,UUID id,boolean ownerOnly) {
        access(reader,id); var g=row(id);
        if(ownerOnly && g.ownerId()!=reader) throw new ApiException(403,"FORBIDDEN","仅发起人可以操作。");
        if(!List.of("DRAFT","CONFIRMING").contains(g.state())) throw ApiException.conflict("GROUP_FINISHED","小组已经完成或关闭。");
        return g;
    }
    @Transactional
    public Group get(long reader,UUID id) {
        clock.lock(); access(reader,id); var g=row(id);
        if("CONFIRMING".equals(g.state()) && !g.expiresAt().isAfter(clock.now())) {invalidate(db,id,"方案已过期，请重新选择。");g=row(id);}
        restoreRecruitTime(id); var activity=activityData(id);
        if(recruitment(id)==null && "PROPOSED".equals(activity.state()) && !activity.startsAt().isAfter(clock.now())) {
            resetActivity(db,id,false);db.sql("update study_group set notice='原候选时间已不可用，请重新提议。' where id=?").param(id).update();activity=activityData(id);g=row(id);
        }
        final int version=g.version();
        var rows=db.sql("select reader_id from study_group_member where group_id=? order by reader_id").param(id).query(Long.class).list();
        boolean joined=members(id).contains(reader);
        var people=new ArrayList<Member>();
        for(long r:rows) {
            String state=db.sql("select state from study_group_member where group_id=? and reader_id=?").params(id,r).query(String.class).single();
            if(!joined && r!=reader) continue;
            if(!state.equals("JOINED") && g.ownerId()!=reader && r!=reader) continue;
            boolean confirmed=db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=? and confirmed_version=?)").params(id,r,version).query(Boolean.class).single();
            var p=study.profile(r,activity.weekStart());
            boolean requested=db.sql("select requested from study_group_member where group_id=? and reader_id=?").params(id,r).query(Boolean.class).single();
            people.add(new Member(p.publicId(),p.nickname(),state,r==reader,confirmed,activity.weekStart().equals(p.weekStart()),activeSeat(r),study.enabled(r),requested,
                    db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=? and activity_confirmed_version=?)").params(id,r,activity.version()).query(Boolean.class).single()));
        }
        var assigned=new ArrayList<Assignment>();
        if(joined) for(var s:db.sql("select reader_id,shop_id,seat_id,starts_at,ends_at from study_group_seat where group_id=? order by reader_id").param(id).query(SeatRow.class).list()) {
            var data=db.sql("select s.slug,s.name,l.label from shop s join library_seat l on l.shop_id=s.id where l.id=?").param(s.seatId()).query((rs,n)->new String[]{rs.getString(1),rs.getString(2),rs.getString(3)}).single();
            assigned.add(new Assignment(study.publicId(s.readerId()),study.profile(s.readerId()).nickname(),s.seatId(),data[2],data[0],data[1],s.startsAt(),s.endsAt()));
        }
        return new Group(g.id(),g.title(),g.state(),g.version(),g.expiresAt(),g.notice(),g.ownerId()==reader,g.ownerId()==reader?g.joinToken():null,people,
                joined && !List.of("BOOKED","CLOSED").contains(g.state())?common(id):List.of(),assigned,
                new Activity(activity.goal(),activity.durationMinutes(),activity.weekStart(),activity.state(),activity.version(),joined?activity.startsAt():null,joined?activity.endsAt():null,joined && timeConflict(id,activity)),db.sql("select kind from study_group where id=?").param(id).query(String.class).single(),recruitment(id),recruitment(id)==null?List.of():study.recruitmentWarnings(reader,recruitment(id).startsAt(),recruitment(id).endsAt()));
    }
    @Transactional
    public List<Group> mine(long reader) {return db.sql("select group_id from study_group_member where reader_id=? order by group_id").param(reader).query(UUID.class).list().stream().map(id->get(reader,id)).toList();}
    @Transactional
    public Group create(long reader,String title,UUID chatId) {
        return create(reader,title,chatId,UUID.randomUUID());
    }
    @Transactional
    public Group create(long reader,String title,UUID chatId,UUID requestKey) {
        if(requestKey==null) throw ApiException.invalid("缺少请求标识，请重新提交。");
        clock.lock(); study.ensureProfile(reader);
        var prior=db.sql("select id from study_group where owner_id=? and request_key=?").params(reader,requestKey).query(UUID.class).optional();
        if(prior.isPresent()) {
            var saved=row(prior.get());
            var savedChat=db.sql("select source_chat from study_group where id=?").param(saved.id()).query(UUID.class).optional().orElse(null);
            if(!saved.title().equals(title==null?null:title.strip()) || !Objects.equals(savedChat,chatId)) throw ApiException.conflict("REQUEST_KEY_REUSED","组队内容已变化，请重新提交。");
            return get(reader,prior.get());
        }
        if(db.sql("select count(*) from study_group where owner_id=? and state in ('DRAFT','CONFIRMING')").param(reader).query(Integer.class).single()>=10) throw ApiException.invalid("最多同时发起10个未完成小组。");
        Long other=null;
        if(chatId!=null) other=db.sql("select case when sender_id=? then recipient_id else sender_id end from reader_chat where id=? and status='ACCEPTED' and (sender_id=? or recipient_id=?)")
            .params(reader,chatId,reader,reader).query(Long.class).optional().orElseThrow(()->ApiException.invalid("请从已接受的聊天发起组队。"));
        if(other!=null && (study.blocked(reader,other)||!study.enabled(other))) throw ApiException.invalid("对方暂不可邀请。");
        if(other!=null) study.ensureProfile(other);
        UUID id=UUID.randomUUID();
        db.sql("insert into study_group(id,owner_id,title,join_token,created_at,request_key,source_chat) values(?,?,?,?,?,?,?)").params(id,reader,Inputs.required(title,80,"小组名称"),UUID.randomUUID(),clock.now(),requestKey,chatId).update();
        db.sql("insert into study_group_member(group_id,reader_id,state) values(?,?,'JOINED')").params(id,reader).update();
        if(other!=null) {
            db.sql("insert into study_group_member(group_id,reader_id,state,requested) values(?,?,'PENDING',false)").params(id,other).update();
            db.sql("insert into study_notification(reader_id,group_id,body,created_at) values(?,?,?,?)").params(other,id,"收到组队邀请，请进入小组申请加入。",clock.now()).update();
        }
        db.sql("update study_group set schedule_week=?,kind=case when exists(select 1 from reader_chat where id=source_chat and context='STUDY') then 'PARTNER' else 'FRIENDS' end where id=?").params(study.week(),id).update();
        return get(reader,id);
    }
    @Transactional
    public Group createConfigured(long reader,String title,UUID chatId,UUID requestKey,String goal,Integer duration,LocalDate week) {
        var g=create(reader,title,chatId,requestKey);
        if(goal==null && duration==null && week==null) return g;
        String desiredGoal=Inputs.required(goal,100,"活动目标");
        int desiredDuration=duration==null?60:duration;
        LocalDate desiredWeek=week==null?study.week():week;
        String signature=desiredGoal+"|"+desiredDuration+"|"+desiredWeek;
        var saved=db.sql("select request_activity_config from study_group where id=?").param(g.id()).query(String.class).optional();
        if(saved.isPresent()) {
            if(!saved.get().equals(signature)) throw ApiException.conflict("REQUEST_KEY_REUSED","组队内容已变化，请重新提交。");
            return g;
        }
        if(g.activity().version()!=1) throw ApiException.conflict("REQUEST_KEY_REUSED","组队内容已变化，请重新提交。");
        g=settings(reader,g.id(),new ActivitySettings(1,desiredGoal,desiredDuration,desiredWeek));
        db.sql("update study_group set request_activity_config=? where id=?").params(signature,g.id()).update();
        return g;
    }
    @Transactional
    public Group join(long reader,UUID token) {
        clock.lock(); UUID id=db.sql("select id from study_group where join_token=? and state in ('DRAFT','CONFIRMING')").param(token).query(UUID.class).optional().orElseThrow(()->ApiException.missing("邀请链接已失效。"));
        if(recruitment(id)!=null) throw ApiException.invalid("请在小组招募页核对最新时间后申请加入。");
        study.ensureProfile(reader);
        if(study.blocked(reader,row(id).ownerId())) throw ApiException.missing("邀请链接不可用。");
        if(db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=? and requested)").params(id,reader).query(Boolean.class).single()) return get(reader,id);
        if(db.sql("select count(*) from study_group_member where group_id=?").param(id).query(Integer.class).single()>=30
            && !db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=?)").params(id,reader).query(Boolean.class).single()) throw ApiException.conflict("GROUP_FULL","申请人数已满。");
        db.sql("insert into study_group_member(group_id,reader_id,state) values(?,?,'PENDING') on conflict(group_id,reader_id) do update set requested=true").params(id,reader).update();
        db.sql("insert into study_notification(reader_id,group_id,body,created_at) values(?,?,?,?)").params(row(id).ownerId(),id,"有成员申请加入小组，请审核。",clock.now()).update();
        return get(reader,id);
    }
    @Transactional
    public Group request(long reader,UUID id) {
        clock.lock();editable(reader,id,false);
        if(recruitment(id)!=null) throw ApiException.invalid("请在小组招募页重新确认活动时间。");
        if(db.sql("select requested from study_group_member where group_id=? and reader_id=?").params(id,reader).query(Boolean.class).single()) return get(reader,id);
        db.sql("update study_group_member set requested=true where group_id=? and reader_id=?").params(id,reader).update();
        db.sql("insert into study_notification(reader_id,group_id,body,created_at) values(?,?,?,?)").params(row(id).ownerId(),id,"受邀成员已申请加入，请审核。",clock.now()).update();
        return get(reader,id);
    }
    @Transactional
    public Group approve(long reader,UUID id,UUID target,boolean accept) {
        clock.lock(); editable(reader,id,true); long other=study.reader(target);
        if(!db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=? and state='PENDING')").params(id,other).query(Boolean.class).single()) throw ApiException.invalid("申请已变化。");
        if(accept) {
            if(!db.sql("select requested from study_group_member where group_id=? and reader_id=?").params(id,other).query(Boolean.class).single()) throw ApiException.invalid("需要对方先同意加入邀请。");
            var recruitment=recruitment(id);
            if(recruitment!=null) {
                int applied=db.sql("select coalesce(applied_recruit_version,0) from study_group_member where group_id=? and reader_id=?").params(id,other).query(Integer.class).single();
                if(applied!=recruitment.version()) throw ApiException.conflict("RECRUIT_CHANGED","活动时间已变化，请申请人重新确认。");
                requireRecruitAvailable(other,id,recruitment);
                if(members(id).size()>=recruitment.capacity()) throw ApiException.conflict("GROUP_FULL","小组人数已满。");
            }
            if(members(id).size()>=6) throw ApiException.conflict("GROUP_FULL","每组最多6人。");
            for(long r:members(id)) if(study.blocked(r,other)) throw ApiException.conflict("MEMBER_UNAVAILABLE","无法接纳该成员。");
            if(!study.enabled(other)) throw ApiException.invalid("该账号暂不可加入。");
            db.sql("update study_group_member set state='JOINED' where group_id=? and reader_id=?").params(id,other).update();
        } else db.sql("delete from study_group_member where group_id=? and reader_id=?").params(id,other).update();
        if(accept) membershipChanged(id);
        notifyMembers(id,"小组成员已更新。"); return get(reader,id);
    }
    public List<Plan> plans(long reader,UUID id) {
        editable(reader,id,true); var people=members(id);
        if(people.size()<2 || people.stream().anyMatch(r->!study.enabled(r)||activeSeat(r))) return List.of();
        var a=activityData(id);
        if("CONFIRMED".equals(a.state()) && timeConflict(id,a)) return List.of();
        var common="CONFIRMED".equals(a.state()) ? List.of(new TimeWindows.Window(a.startsAt(),a.endsAt())) : common(id);
        var result=new ArrayList<Plan>();
        for(var venue:libraries.directory()) for(int d=0;d<7;d++) {
            var day=a.weekStart().plusDays(d); if(day.isBefore(clock.now().atZoneSameInstant(StudyPartners.ZONE).toLocalDate())) continue;
            for(var slot:libraries.slots(venue,day)) {
                if(!TimeWindows.contains(common,slot.startsAt(),slot.endsAt())) continue;
                if("CONFIRMED".equals(a.state()) && (!slot.startsAt().isEqual(a.startsAt()) || !slot.endsAt().isEqual(a.endsAt()))) continue;
                var seats=libraries.available(venue.slug(),slot.startsAt()).stream().filter(Libraries.SeatOption::available).toList();
                var best=chooseSeats(seats,people.size()); if(best.isEmpty()) continue;
                boolean known=best.stream().allMatch(s->s.floor()!=null && s.mapRow()!=null && s.mapColumn()!=null);
                boolean consecutive=known && best.stream().allMatch(s->s.floor().equals(best.getFirst().floor())&&s.mapRow().equals(best.getFirst().mapRow()))
                    && best.stream().mapToInt(Libraries.SeatOption::mapColumn).max().orElse(0)-best.stream().mapToInt(Libraries.SeatOption::mapColumn).min().orElse(0)==people.size()-1;
                result.add(new Plan(venue.slug(),venue.name(),slot.startsAt(),slot.endsAt(),best.stream().map(Libraries.SeatOption::id).toList(),best.stream().map(Libraries.SeatOption::label).toList(),consecutive?"同排连续":known?"同楼层临近":"位置未标注，请核对座位图",distance(best)));
            }
        }
        result.sort(Comparator.comparing(Plan::startsAt).thenComparingInt(p->p.placement().equals("同排连续")?0:1).thenComparingInt(Plan::distance).thenComparing(Plan::slug));
        return result.stream().limit(10).toList();
    }
    static int distance(List<Libraries.SeatOption> seats) {
        if(seats.stream().anyMatch(s->s.floor()==null||s.mapRow()==null||s.mapColumn()==null)) return 10000;
        int sum=0; for(var a:seats) for(var b:seats) sum+=Math.abs(a.floor()-b.floor())*1000+Math.abs(a.mapRow()-b.mapRow())+Math.abs(a.mapColumn()-b.mapColumn()); return sum;
    }
    static List<Libraries.SeatOption> chooseSeats(List<Libraries.SeatOption> seats,int count) {
        List<Libraries.SeatOption> best=List.of(); int score=Integer.MAX_VALUE;
        for(var anchor:seats) {
            if(anchor.floor()==null||anchor.mapRow()==null||anchor.mapColumn()==null) continue;
            var consecutive=seats.stream().filter(s->Objects.equals(s.floor(),anchor.floor()) && s.area().equals(anchor.area()) && Objects.equals(s.mapRow(),anchor.mapRow()) && s.mapColumn()!=null && s.mapColumn()>=anchor.mapColumn() && s.mapColumn()<anchor.mapColumn()+count).sorted(Comparator.comparingInt(Libraries.SeatOption::mapColumn)).toList();
            if(consecutive.size()==count) return consecutive;
        }
        for(var anchor:seats) {
            var nearby=seats.stream().filter(s->Objects.equals(s.floor(),anchor.floor())&&s.area().equals(anchor.area()))
                .sorted(Comparator.<Libraries.SeatOption>comparingInt(s->s.mapRow()==null||anchor.mapRow()==null?10000:Math.abs(s.mapRow()-anchor.mapRow())+Math.abs(s.mapColumn()-anchor.mapColumn())).thenComparingLong(Libraries.SeatOption::id)).limit(count).toList();
            if(nearby.size()<count) continue;
            int cost=distance(nearby);
            boolean consecutive=nearby.stream().allMatch(s->s.mapRow()!=null&&s.mapRow().equals(anchor.mapRow())) && nearby.stream().allMatch(s->s.mapColumn()!=null)
                && nearby.stream().mapToInt(Libraries.SeatOption::mapColumn).max().orElse(0)-nearby.stream().mapToInt(Libraries.SeatOption::mapColumn).min().orElse(0)==count-1;
            if(consecutive) cost-=100000;
            if(cost<score) {score=cost;best=nearby;}
        }
        return best;
    }
    @Transactional
    public Group select(long reader,UUID id,Selection input) {
        if(input==null || input.startsAt()==null || input.slug()==null || input.seatIds()==null) throw ApiException.invalid("请选择完整的预约方案。");
        clock.lock(); var g=editable(reader,id,true);
        if(g.version()!=input.version()) throw ApiException.conflict("GROUP_CHANGED","小组已变化，请刷新。");
        var plan=plans(reader,id).stream().filter(p->p.slug().equals(input.slug())&&p.startsAt().isEqual(input.startsAt())&&p.seatIds().equals(input.seatIds())).findFirst()
            .orElseThrow(()->ApiException.conflict("PLAN_UNAVAILABLE","方案已变化，请重新查询。"));
        invalidate(db,id,""); int version=row(id).version();
        var expiry=clock.now().plusMinutes(15); if(expiry.isAfter(plan.startsAt())) expiry=plan.startsAt();
        db.sql("update study_group set state='CONFIRMING',expires_at=? where id=?").params(expiry,id).update();
        long shop=libraries.venue(plan.slug()).shopId(); var people=members(id);
        for(int i=0;i<people.size();i++) db.sql("insert into study_group_seat(group_id,reader_id,shop_id,seat_id,starts_at,ends_at) values(?,?,?,?,?,?)").params(id,people.get(i),shop,plan.seatIds().get(i),plan.startsAt(),plan.endsAt()).update();
        notifyMembers(id,"已选择预约方案，请在15分钟内确认。确认期间不占座。"); return get(reader,id);
    }
    @Transactional
    public Group confirm(long reader,UUID id,int version) {
        clock.lock(); access(reader,id); var g=row(id);
        if(g.state().equals("BOOKED") && g.version()==version) return get(reader,id);
        if(!g.state().equals("CONFIRMING")||g.version()!=version) throw ApiException.conflict("GROUP_CHANGED","方案已变化，请刷新。");
        if(!members(id).contains(reader)) throw new ApiException(403,"FORBIDDEN","加入小组后才能确认。");
        if(!g.expiresAt().isAfter(clock.now())) {invalidate(db,id,"方案已过期，请重新选择。");return get(reader,id);}
        db.sql("update study_group_member set confirmed_version=? where group_id=? and reader_id=?").params(version,id,reader).update();
        int pending=db.sql("select count(*) from study_group_member where group_id=? and state='JOINED' and (confirmed_version is null or confirmed_version<>?)").params(id,version).query(Integer.class).single();
        if(pending>0) return get(reader,id);
        var selections=db.sql("select reader_id,shop_id,seat_id,starts_at,ends_at from study_group_seat where group_id=? order by reader_id").param(id).query(SeatRow.class).list();
        String issue=null; var people=members(id);
        if(people.size()<2||people.size()>6||selections.size()!=people.size()) issue="小组成员发生变化。";
        for(var seat:selections) {
            if(!study.enabled(seat.readerId())||activeSeat(seat.readerId())) {issue="有成员账号不可用或已有有效座位预约。";break;}
            for(long other:people) if(study.blocked(seat.readerId(),other)) issue="成员联系状态发生变化。";
            String slug=db.sql("select slug from shop where id=?").param(seat.shopId()).query(String.class).single();
            try {
                var slot=libraries.requireSlot(libraries.venue(slug),seat.startsAt());
                if(!slot.endsAt().isEqual(seat.endsAt())) issue="场馆时段长度发生变化。";
                if(!TimeWindows.contains(study.free(seat.readerId(),activityData(id).weekStart(),id),slot.startsAt(),slot.endsAt())) issue="成员空档发生变化。";
                if(libraries.available(slug,seat.startsAt()).stream().noneMatch(s->s.id()==seat.seatId()&&s.available())) issue="有座位已被预约或停用。";
            } catch(ApiException e) {issue=e.getMessage();}
        }
        if(issue!=null) {invalidate(db,id,issue+" 全组未产生预约，请重新选择方案。");notifyMembers(id,"预约方案失效，全组未产生预约。");return get(reader,id);}
        for(var seat:selections) {
            String slug=db.sql("select slug from shop where id=?").param(seat.shopId()).query(String.class).single();
            UUID key=UUID.nameUUIDFromBytes((id+":"+version+":"+seat.readerId()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var booking=reservations.create(seat.readerId(),slug,new SeatReservations.Create(seat.seatId(),seat.startsAt(),key));
            db.sql("update seat_reservation set group_id=? where id=?").params(id,booking.id()).update();
        }
        db.sql("update study_group set state='BOOKED',notice='整组预约成功，各自管理自己的座位。' where id=?").param(id).update();
        notifyMembers(id,"整组预约成功，请到我的安排查看自己的座位。");return get(reader,id);
    }
    @Transactional
    public void leave(long reader,UUID id) {
        clock.lock(); var g=editable(reader,id,false);
        if(!members(id).contains(reader)) {db.sql("delete from study_group_member where group_id=? and reader_id=?").params(id,reader).update();return;}
        if(g.ownerId()==reader) {db.sql("update study_group set activity_state='CANCELLED',activity_version=activity_version+1 where id=?").param(id).update();db.sql("update study_group set state='CLOSED',version=version+1,notice='发起人已关闭小组。' where id=?").param(id).update();notifyMembers(id,"小组已关闭。");}
        else {db.sql("delete from study_group_member where group_id=? and reader_id=?").params(id,reader).update();membershipChanged(id);notifyMembers(id,"有成员退出小组。");}
    }
    private void membershipChanged(UUID id) {
        invalidateSeats(db,id,"成员已更新，已有时间确认保留；请核对当前确认进度。");
        refreshTimeState(id);
    }
    private void refreshTimeState(UUID id) {
        var a=activityData(id);
        if(!List.of("PROPOSED","CONFIRMED").contains(a.state())) return;
        int pending=db.sql("select count(*) from study_group_member where group_id=? and state='JOINED' and activity_confirmed_version is distinct from ?").params(id,a.version()).query(Integer.class).single();
        boolean confirmed=members(id).size()>=2 && pending==0;
        db.sql("update study_group set activity_state=? where id=?").params(confirmed?"CONFIRMED":"PROPOSED",id).update();
    }
    @Transactional
    public Group settings(long reader,UUID id,ActivitySettings input) {
        clock.lock(); editable(reader,id,true);var a=activityData(id);
        if(recruitment(id)!=null) throw ApiException.invalid("请使用调整招募时间修改活动。");
        if(input.version()!=a.version()) throw ApiException.conflict("GROUP_CHANGED","活动已变化，请刷新。");
        study.requireWeek(input.weekStart());
        if(input.durationMinutes()<15 || input.durationMinutes()>480) throw ApiException.invalid("活动时长须为15–480分钟。");
        String goal=Inputs.required(input.goal(),100,"活动目标");
        if(a.durationMinutes()==input.durationMinutes() && a.weekStart().equals(input.weekStart())) {
            db.sql("update study_group set activity_goal=? where id=?").params(goal,id).update();return get(reader,id);
        }
        invalidate(db,id,"活动要求已更新，请重新约定时间。");resetActivity(db,id,true);
        db.sql("update study_group set activity_goal=?,duration_minutes=?,schedule_week=? where id=?")
                .params(goal,input.durationMinutes(),input.weekStart(),id).update();
        notifyMembers(id,"活动要求已更新，请重新确认时间。");return get(reader,id);
    }
    @Transactional
    public Group proposeTime(long reader,UUID id,TimeSelection input) {
        clock.lock();editable(reader,id,true);var a=activityData(id);
        if(recruitment(id)!=null) throw ApiException.invalid("请使用调整招募时间修改活动。");
        if(input.version()!=a.version()) throw ApiException.conflict("GROUP_CHANGED","活动已变化，请刷新。");
        if(input.startsAt()==null || !input.startsAt().isAfter(clock.now()) || input.startsAt().getSecond()!=0 || input.startsAt().getNano()!=0)
            throw ApiException.invalid("请选择未来的完整分钟时间。");
        var end=input.startsAt().plusMinutes(a.durationMinutes());
        if(!TimeWindows.contains(common(id),input.startsAt(),end)) throw ApiException.conflict("TIME_UNAVAILABLE","该时间不在全员共同空档内，请刷新。");
        invalidate(db,id,"已提出新的活动时间，等待全员确认。");resetActivity(db,id,true);
        db.sql("update study_group set activity_state='PROPOSED',activity_start=?,activity_end=? where id=?").params(input.startsAt(),end,id).update();
        notifyMembers(id,"发起人提出活动时间，请确认是否方便。");return get(reader,id);
    }
    @Transactional
    public Group confirmTime(long reader,UUID id,int version) {
        clock.lock();editable(reader,id,false);var a=activityData(id);
        if(!members(id).contains(reader)) throw new ApiException(403,"FORBIDDEN","正式加入小组后才能确认。");
        if(a.version()==version && a.state().equals("CONFIRMED")) return get(reader,id);
        if(a.version()!=version || !a.state().equals("PROPOSED")) throw ApiException.conflict("GROUP_CHANGED","活动时间已变化，请刷新。");
        if(!a.startsAt().isAfter(clock.now())) throw ApiException.conflict("TIME_UNAVAILABLE","活动已开始，请重新约定未来时间。");
        if(!study.enabled(reader)) throw ApiException.conflict("MEMBER_UNAVAILABLE","账号暂不可用。");
        for(long other:members(id)) if(other!=reader && study.blocked(reader,other)) throw ApiException.conflict("MEMBER_UNAVAILABLE","成员联系状态发生变化，请先处理成员关系。");
        db.sql("update study_group_member set activity_confirmed_version=? where group_id=? and reader_id=?").params(version,id,reader).update();
        int pending=db.sql("select count(*) from study_group_member where group_id=? and state='JOINED' and activity_confirmed_version is distinct from ?")
                .params(id,version).query(Integer.class).single();
        if(pending==0 && members(id).size()>=2) {
            db.sql("update study_group set activity_state='CONFIRMED',notice='全员已确认活动时间，可按需继续预约座位。' where id=?").param(id).update();
            notifyMembers(id,"全员已确认活动时间，已加入我的安排；需要座位时可继续预约。");
        }
        return get(reader,id);
    }
    @Transactional
    public Group declineTime(long reader,UUID id,int version) {
        clock.lock();editable(reader,id,false);var a=activityData(id);
        if(!members(id).contains(reader)) throw new ApiException(403,"FORBIDDEN","正式成员才能反馈时间。");
        if(a.version()!=version || !List.of("PROPOSED","CONFIRMED").contains(a.state())) throw ApiException.conflict("GROUP_CHANGED","活动时间已变化，请刷新。");
        if(!a.startsAt().isAfter(clock.now())) throw ApiException.conflict("TIME_UNAVAILABLE","活动已开始，不能修改表态。");
        invalidateSeats(db,id,"有成员反馈时间不方便，请协商时间；其他成员的确认保留。");
        db.sql("update study_group_member set activity_confirmed_version=null where group_id=? and reader_id=?").params(id,reader).update();
        refreshTimeState(id);notifyMembers(id,"有成员反馈时间不方便，请协商时间。");return get(reader,id);
    }
    @Transactional
    public List<Arrangement> arrangements(long reader) {
        clock.lock();
        return db.sql("select g.id,g.title,g.activity_start as starts_at,g.activity_end as ends_at,g.activity_state as state from study_group g join study_group_member m on m.group_id=g.id where m.reader_id=? and m.state='JOINED' and g.activity_start is not null and g.activity_state in ('CONFIRMED','CANCELLED') order by g.activity_start")
                .param(reader).query((rs,n)->new Arrangement(rs.getObject("id",UUID.class),rs.getString("title"),rs.getObject("starts_at",OffsetDateTime.class),rs.getObject("ends_at",OffsetDateTime.class),rs.getString("state"),false)).list().stream()
                .map(a->new Arrangement(a.id(),a.title(),a.startsAt(),a.endsAt(),a.state(),a.state().equals("CONFIRMED") && timeConflict(a.id(),activityData(a.id())))).toList();
    }
    public List<Notification> notifications(long reader) {return db.sql("select id,group_id,body,seen,created_at from study_notification where reader_id=? order by id desc limit 100").param(reader).query(Notification.class).list();}
    public void seen(long reader,long id) {db.sql("update study_notification set seen=true where reader_id=? and id=?").params(reader,id).update();}

    void requireRecruitAvailable(long reader,UUID id,Recruitment r) {
        if(!study.enabled(reader) || !r.startsAt().isAfter(clock.now())) throw ApiException.invalid("活动已开始或账号不可用。");
        LocalDate week=r.startsAt().atZoneSameInstant(StudyPartners.ZONE).toLocalDate().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
        study.requireWeek(week);
        if(!TimeWindows.contains(study.recruitmentFree(reader,week,id),r.startsAt(),r.endsAt())) throw ApiException.conflict("TIME_UNAVAILABLE","活动时间与私人安排、已有预约或已确认的活动冲突，请调整时间。");
    }
    @Transactional
    public Group applyRecruit(long reader,UUID id,int version) {
        clock.lock();var g=row(id);var r=recruitment(id);
        if(r==null || !"OPEN".equals(r.state()) || !List.of("DRAFT","CONFIRMING").contains(g.state()) || !study.enabled(g.ownerId())) throw ApiException.missing("小组当前未开放招募。");
        if(r.version()!=version) throw ApiException.conflict("RECRUIT_CHANGED","招募已更新，请刷新后重新申请。");
        if(members(id).contains(reader)) return get(reader,id);
        if(members(id).size()>=r.capacity()) throw ApiException.conflict("GROUP_FULL","小组人数已满。");
        for(long other:members(id)) if(study.blocked(reader,other)) throw ApiException.missing("无法申请该小组。");
        study.ensureProfile(reader);requireRecruitAvailable(reader,id,r);
        if(db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=? and requested and applied_recruit_version=?)").params(id,reader,version).query(Boolean.class).single()) return get(reader,id);
        if(db.sql("select count(*) from study_group_member where group_id=?").param(id).query(Integer.class).single()>=30 && !db.sql("select exists(select 1 from study_group_member where group_id=? and reader_id=?)").params(id,reader).query(Boolean.class).single()) throw ApiException.conflict("GROUP_FULL","申请人数已满。");
        db.sql("insert into study_group_member(group_id,reader_id,state,requested,applied_recruit_version) values(?,?,'PENDING',true,?) on conflict(group_id,reader_id) do update set requested=true,applied_recruit_version=excluded.applied_recruit_version").params(id,reader,version).update();
        db.sql("insert into study_notification(reader_id,group_id,body,created_at) values(?,?,?,?)").params(g.ownerId(),id,"有同学申请加入学习小组，请审核。",clock.now()).update();
        return get(reader,id);
    }
}
