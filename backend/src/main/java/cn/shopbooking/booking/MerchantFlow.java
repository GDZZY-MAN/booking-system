package cn.shopbooking.booking;

import cn.shopbooking.account.Accounts.Viewer;
import cn.shopbooking.schedule.ScheduleService;
import cn.shopbooking.shop.ShopService;
import cn.shopbooking.web.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MerchantFlow {
    public record Config(boolean enabled,String mode) {}
    public record Action(int version,UUID requestKey,Integer minutes,boolean confirmedConflict) {}
    public record Take(long serviceId,Long employeeId,String customerName,String contact,UUID requestKey) {}
    public record Progress(UUID bookingId,long employeeId,String serviceState,int version,OffsetDateTime actualStartedAt,OffsetDateTime actualEndedAt,OffsetDateTime estimatedStartAt,OffsetDateTime estimatedEndAt,int aheadCount,boolean unknown,boolean delayed) {}
    public record TicketView(UUID id,String slug,String shopName,int number,String state,String serviceName,int durationMinutes,Long employeeId,String employeeName,UUID bookingId,String customerName,String contact,OffsetDateTime calledUntil,int aheadCount,int inServiceCount,OffsetDateTime estimatedStartAt,Long waitMinutes,boolean unknown,OffsetDateTime createdAt) {}
    public record Issued(TicketView ticket,String viewToken) {}
    public record Preview(boolean enabled,String mode,int aheadCount,int inServiceCount,OffsetDateTime estimatedStartAt,Long waitMinutes,boolean unknown,boolean canJoin) {}
    public record ServiceOrder(UUID id,String serviceName,String employeeName,String customerName,String contact,OffsetDateTime startsAt,OffsetDateTime endsAt,String source) {}
    public record Snapshot(Config config,List<TicketView> tickets,List<Progress> bookings,List<ServiceOrder> orders,List<ShopService.Offering> services,List<ScheduleService.Employee> employees) {}
    public record Impact(UUID bookingId,String customerName,OffsetDateTime originalStartAt,OffsetDateTime estimatedStartAt) {}
    public record ExtensionPreview(int version,OffsetDateTime expectedEndAt,List<Impact> affected) {}
    public record Notice(long id,UUID bookingId,String body,boolean seen,OffsetDateTime createdAt) {}
    private record B(UUID id,long shopId,Long readerId,long serviceId,long employeeId,String serviceName,String employeeName,String customerName,String contact,OffsetDateTime startsAt,OffsetDateTime endsAt,String status,String source,String serviceState,OffsetDateTime actualStartedAt,OffsetDateTime actualEndedAt,OffsetDateTime expectedEndAt,int executionVersion) {}
    private record T(UUID id,long shopId,Long readerId,long serviceId,String serviceName,int durationMinutes,Long employeeId,String customerName,String contact,LocalDate queuedOn,int number,String state,UUID bookingId,OffsetDateTime calledUntil,String viewToken,String requestSignature,OffsetDateTime createdAt) {}
    private record Span(OffsetDateTime start,OffsetDateTime end) {}
    private record Allocation(long employee,OffsetDateTime start,OffsetDateTime end) {}
    private record Projection(Map<UUID,Progress> bookings,Map<UUID,Allocation> tickets,Set<Long> unknown,Map<Long,List<Span>> occupied) {}
    private final JdbcClient db; private final ShopService shops; private final ScheduleService schedules; private final Clock clock;
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    private final SecureRandom random=new SecureRandom();
    public MerchantFlow(JdbcClient db,ShopService shops,ScheduleService schedules,Clock clock){this.db=db;this.shops=shops;this.schedules=schedules;this.clock=clock;}
    private OffsetDateTime now(){return OffsetDateTime.ofInstant(clock.instant(),ZONE);}
    private LocalDate day(){return now().toLocalDate();}
    private OffsetDateTime midnight(){return day().atStartOfDay(ZONE).toOffsetDateTime();}
    private OffsetDateTime minuteNow(){var n=now();return n.truncatedTo(ChronoUnit.MINUTES).plusMinutes(n.getSecond()!=0||n.getNano()!=0?1:0);}
    private void lock(long shop){shops.lockConfiguration(shop);clean(shop);}
    private void staff(Viewer v,long employee){if(!"OWNER".equals(v.role()) && !("EMPLOYEE".equals(v.role()) && Objects.equals(v.employeeId(),employee)))throw new ApiException(403,"FORBIDDEN","只能操作自己负责的服务。");}
    private B booking(long shop,UUID id){return db.sql("select * from booking where shop_id=? and id=?").params(shop,id).query(B.class).optional().orElseThrow(()->ApiException.missing("预约不存在。"));}
    private T ticket(long shop,UUID id){return db.sql("select * from queue_ticket where shop_id=? and id=?").params(shop,id).query(T.class).optional().orElseThrow(()->ApiException.missing("号码不存在。"));}
    private List<B> bookings(long shop){return db.sql("select * from booking where shop_id=? and status='CONFIRMED' and (ends_at>=? or service_state='IN_SERVICE') order by starts_at,id").params(shop,midnight()).query(B.class).list();}
    private List<T> tickets(long shop){return db.sql("select * from queue_ticket where shop_id=? and (queued_on=? or state='IN_SERVICE') order by queued_on,number").params(shop,day()).query(T.class).list();}
    private Config config(long shop){return db.sql("select queue_enabled as enabled,queue_mode as mode from shop where id=?").param(shop).query(Config.class).single();}
    private void clean(long shop){
        db.sql("update booking b set status='CANCELLED',execution_version=execution_version+1 where b.shop_id=? and b.service_state='CALLED' and exists(select 1 from queue_ticket q where q.booking_id=b.id and (q.called_until<=? or q.queued_on<?))").params(shop,now(),day()).update();
        db.sql("update queue_ticket set state=case when queued_on<? then 'EXPIRED' else 'NO_SHOW' end where shop_id=? and state in ('WAITING','CALLED') and (queued_on<? or (state='CALLED' and called_until<=?))").params(day(),shop,day(),now()).update();
        db.sql("update booking set service_state='NO_SHOW',execution_version=execution_version+1 where shop_id=? and service_state='WAITING' and starts_at<?").params(shop,midnight()).update();
    }
    @Scheduled(fixedDelay=60000,initialDelay=60000)
    @Transactional
    public void cleanup(){for(long shop:db.sql("select id from shop where resource_kind='MERCHANT' order by id").query(Long.class).list())lock(shop);}
    private Projection project(long shop,UUID override,OffsetDateTime endOverride){
        var orders=bookings(shop);var points=new LinkedHashMap<UUID,Progress>();var spans=new HashMap<Long,List<Span>>();var unknown=new HashSet<Long>();
        var employees=new TreeSet<Long>();for(var b:orders)employees.add(b.employeeId());
        for(long employee:employees){
            var current=orders.stream().filter(b->b.employeeId()==employee).toList();OffsetDateTime cursor=now();int ahead=0;
            for(var b:current)if(b.serviceState().equals("IN_SERVICE")){
                var end=b.id().equals(override)?endOverride:b.expectedEndAt();boolean overdue=end==null||!end.isAfter(now());
                if(overdue)unknown.add(employee);else cursor=end;
                points.put(b.id(),progress(b,b.actualStartedAt(),end,0,overdue));
                spans.computeIfAbsent(employee,k->new ArrayList<>()).add(new Span(b.actualStartedAt(),overdue?midnight().plusDays(1):end));
            }
            for(var b:current){
                if(b.serviceState().equals("IN_SERVICE"))continue;
                if(List.of("COMPLETED","NO_SHOW").contains(b.serviceState())){points.put(b.id(),progress(b,b.actualStartedAt(),b.actualEndedAt(),0,false));continue;}
                if(b.serviceState().equals("LEGACY") && !b.endsAt().isAfter(now())){points.put(b.id(),progress(b,b.startsAt(),b.endsAt(),0,false));continue;}
                if(b.source().equals("QUEUE") && b.serviceState().equals("CALLED")){
                    points.put(b.id(),progress(b,b.startsAt(),b.endsAt(),0,false));spans.computeIfAbsent(employee,k->new ArrayList<>()).add(new Span(b.startsAt(),b.endsAt()));if(b.endsAt().isAfter(cursor))cursor=b.endsAt();continue;
                }
                if(b.startsAt().isBefore(midnight()) && b.serviceState().equals("WAITING"))continue;
                boolean uncertain=unknown.contains(employee);var start=b.startsAt().isAfter(cursor)?b.startsAt():cursor;
                var end=start.plus(Duration.between(b.startsAt(),b.endsAt()));
                points.put(b.id(),progress(b,uncertain?null:start,uncertain?null:end,ahead,uncertain));ahead++;
                spans.computeIfAbsent(employee,k->new ArrayList<>()).add(new Span(b.startsAt(),b.endsAt()));
                if(!uncertain){spans.get(employee).add(new Span(start,end));cursor=end;}
            }
        }
        var allocations=new LinkedHashMap<UUID,Allocation>();
        for(var q:tickets(shop))if(q.state().equals("WAITING") && q.queuedOn().equals(day())){
            var best=allocate(shop,q.serviceId(),q.employeeId(),q.durationMinutes()+5,spans,unknown);
            if(best!=null){allocations.put(q.id(),best);spans.computeIfAbsent(best.employee(),k->new ArrayList<>()).add(new Span(best.start(),best.end()));}
        }
        return new Projection(points,allocations,unknown,spans);
    }
    private Progress progress(B b,OffsetDateTime start,OffsetDateTime end,int ahead,boolean unknown){return new Progress(b.id(),b.employeeId(),b.serviceState(),b.executionVersion(),b.actualStartedAt(),b.actualEndedAt(),start,end,ahead,unknown,start!=null&&start.isAfter(b.startsAt().plusMinutes(1)));}
    private Allocation allocate(long shop,long service,Long selected,int minutes,Map<Long,List<Span>> spans,Set<Long> unknown){
        Allocation best=null;
        for(var employee:schedules.eligible(shop,service)){
            if(selected!=null && employee.id()!=selected || unknown.contains(employee.id()))continue;
            var blocked=new ArrayList<>(spans.getOrDefault(employee.id(),List.of()));blocked.sort(Comparator.comparing(Span::start));
            for(var shift:schedules.shiftsFor(employee.id(),day())){
                var start=midnight().plusMinutes(shift.startMinute());if(start.isBefore(minuteNow()))start=minuteNow();var limit=midnight().plusMinutes(shift.endMinute());
                for(var block:blocked)if(start.isBefore(block.end())&&start.plusMinutes(minutes).isAfter(block.start()))start=block.end();
                var end=start.plusMinutes(minutes);
                if(!end.isAfter(limit) && (best==null||start.isBefore(best.start())||start.isEqual(best.start())&&employee.id()<best.employee()))best=new Allocation(employee.id(),start,end);
            }
        }
        return best;
    }
    public List<Bookings.Slot> executionBlocks(long shop,long employee,LocalDate date){
        var projection=project(shop,null,null);var result=new ArrayList<Bookings.Slot>();
        for(var span:projection.occupied().getOrDefault(employee,List.of()))result.add(new Bookings.Slot(span.start(),span.end()));
        // Waiting queue numbers are estimates, not reservations. Only called/running work blocks new bookings.
        for(var q:tickets(shop))if(q.state().equals("WAITING")){
            var allocation=projection.tickets().get(q.id());if(allocation!=null)result.removeIf(s->s.startsAt().equals(allocation.start())&&s.endsAt().equals(allocation.end()));
        }
        return result;
    }
    public void requireAvailable(long shop,long employee,OffsetDateTime start,OffsetDateTime end){
        if(executionBlocks(shop,employee,start.atZoneSameInstant(ZONE).toLocalDate()).stream().anyMatch(s->start.isBefore(s.endsAt())&&end.isAfter(s.startsAt())))throw ApiException.conflict("SLOT_UNAVAILABLE","该员工的服务进度已变化，请重新选择时段。");
    }
    @Transactional
    public Config configure(Viewer v,Config input){
        lock(v.shopId());if(!"OWNER".equals(v.role()))throw new ApiException(403,"FORBIDDEN","仅店主可以设置排队。");
        if(input==null||!List.of("EMPLOYEE","SHOP").contains(input.mode()==null?"":input.mode()))throw ApiException.invalid("请选择排队模式。");
        if(!config(v.shopId()).mode().equals(input.mode()) && unfinished(v.shopId())>0)throw ApiException.conflict("QUEUE_ACTIVE","请先处理未结束的号码，再切换排队模式。");
        db.sql("update shop set queue_enabled=?,queue_mode=? where id=?").params(input.enabled(),input.mode(),v.shopId()).update();return config(v.shopId());
    }
    public int unfinished(long shop){return db.sql("select count(*) from queue_ticket where shop_id=? and state in ('WAITING','CALLED','IN_SERVICE')").param(shop).query(Integer.class).single();}
    private Preview preview(long shop,long service,Long employee){
        var c=config(shop);var projection=project(shop,null,null);var selection=c.mode().equals("EMPLOYEE")?employee:null;
        if(selection!=null)schedules.member(shop,selection);
        var offering=shops.activeOffering(shop,service);
        var allocation=c.mode().equals("EMPLOYEE")&&selection==null?null:allocate(shop,service,selection,offering.durationMinutes()+5,projection.occupied(),projection.unknown());
        int ahead=(int)tickets(shop).stream().filter(q->q.state().equals("WAITING")&&(c.mode().equals("SHOP")||Objects.equals(q.employeeId(),selection))).count();
        int running=(int)bookings(shop).stream().filter(b->b.serviceState().equals("IN_SERVICE")&&(c.mode().equals("SHOP")||Objects.equals(b.employeeId(),selection))).count();
        return new Preview(c.enabled(),c.mode(),ahead,running,allocation==null?null:allocation.start(),allocation==null?null:Math.max(0,Duration.between(now(),allocation.start()).toMinutes()),!projection.unknown().isEmpty()&&allocation==null,c.enabled()&&allocation!=null);
    }
    public record AppointmentPreview(int aheadCount,int inServiceCount,OffsetDateTime estimatedStartAt,long minutesUntilStart,boolean unknown) {}
    @Transactional
    public AppointmentPreview appointmentPreview(String slug,long employee,OffsetDateTime selected){
        var shop=shops.published(slug);lock(shop.id());schedules.member(shop.id(),employee);
        if(selected==null || selected.isBefore(now().minusMinutes(1)) || selected.isAfter(now().plusDays(30)))throw ApiException.invalid("请选择未来30天内的时段。");
        var date=selected.atZoneSameInstant(ZONE).toLocalDate();var startOfDay=date.atStartOfDay(ZONE).toOffsetDateTime();
        var p=project(shop.id(),null,null);int ahead=0,running=0;var estimated=selected;
        for(var b:bookings(shop.id()))if(b.employeeId()==employee && !List.of("COMPLETED","NO_SHOW").contains(b.serviceState())){
            if(b.serviceState().equals("IN_SERVICE"))running++;
            if(b.source().equals("APPOINTMENT")&&!b.serviceState().equals("IN_SERVICE")&&!b.startsAt().isBefore(startOfDay)&&b.startsAt().isBefore(selected)&&(!b.serviceState().equals("LEGACY")||b.endsAt().isAfter(now())))ahead++;
            var point=p.bookings().get(b.id());if(b.startsAt().isBefore(selected)&&point!=null&&point.estimatedEndAt()!=null&&point.estimatedEndAt().isAfter(estimated))estimated=point.estimatedEndAt();
        }
        boolean unknown=date.equals(day())&&p.unknown().contains(employee);
        return new AppointmentPreview(ahead,running,unknown?null:estimated,Math.max(0,(Duration.between(now(),selected).getSeconds()+59)/60),unknown);
    }
    @Transactional
    public Preview publicPreview(String slug,long service,Long employee){var shop=shops.published(slug);lock(shop.id());return preview(shop.id(),service,employee);}
    @Transactional
    public Issued take(String slug,Take input,Long reader,Viewer operator){
        var shop=operator==null?shops.published(slug):shops.get(operator.shopId());lock(shop.id());
        if(!shop.published()||!"APPROVED".equals(shop.merchantState()))throw ShopService.notPublished();
        String name=Inputs.required(input.customerName(),60,"称呼"),contact=Inputs.required(input.contact(),80,"联系方式");
        if(input.requestKey()==null)throw ApiException.invalid("缺少请求标识。");
        var cfg=config(shop.id());Long selected=cfg.mode().equals("SHOP")?null:input.employeeId();
        String signature=reader+"|"+input.serviceId()+"|"+input.employeeId()+"|"+name+"|"+contact;
        var previous=db.sql("select * from queue_ticket where shop_id=? and request_key=?").params(shop.id(),input.requestKey()).query(T.class).optional();
        if(previous.isPresent()){
            var q=previous.get();if(!signature.equals(q.requestSignature()))throw ApiException.conflict("REQUEST_KEY_REUSED","取号内容已变化，请重新提交。");
            return new Issued(view(q,project(shop.id(),null,null),operator!=null),q.viewToken());
        }
        if(!preview(shop.id(),input.serviceId(),selected).canJoin())throw ApiException.conflict("QUEUE_UNAVAILABLE","排队未开放、员工未选择或当天已无足够空档。");
        if(operator!=null && operator.employeeId()!=null){if(selected==null)throw new ApiException(403,"FORBIDDEN","全店队列请由店主代取号。");staff(operator,selected);}
        if(reader!=null && db.sql("select exists(select 1 from queue_ticket where shop_id=? and reader_id=? and state in ('WAITING','CALLED','IN_SERVICE'))").params(shop.id(),reader).query(Boolean.class).single())throw ApiException.conflict("ALREADY_QUEUED","你在这家店已有未结束号码。");
        var offering=shops.activeOffering(shop.id(),input.serviceId());UUID id=UUID.randomUUID();byte[] secret=new byte[32];random.nextBytes(secret);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        int number=db.sql("select coalesce(max(number),0)+1 from queue_ticket where shop_id=? and queued_on=?").params(shop.id(),day()).query(Integer.class).single();
        db.sql("insert into queue_ticket(id,shop_id,reader_id,service_id,service_name,duration_minutes,employee_id,customer_name,contact,queued_on,number,view_token,request_key,request_signature,created_at) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")
            .params(id,shop.id(),reader,offering.id(),offering.name(),offering.durationMinutes(),selected,name,contact,day(),number,token,input.requestKey(),signature,now()).update();
        var q=ticket(shop.id(),id);return new Issued(view(q,project(shop.id(),null,null),operator!=null),token);
    }
    private TicketView view(T q,Projection projection,boolean privateData){
        var shop=shops.get(q.shopId());var allocation=projection.tickets().get(q.id());B b=q.bookingId()==null?null:booking(q.shopId(),q.bookingId());
        Long employee=b!=null?b.employeeId():allocation!=null?allocation.employee():q.employeeId();String employeeName=employee==null?"待分配":schedules.member(q.shopId(),employee).name();
        var point=b==null?null:projection.bookings().get(b.id());var start=allocation!=null?allocation.start():point!=null?point.estimatedStartAt():b!=null?b.startsAt():null;
        var cfg=config(q.shopId());int ahead=(int)tickets(q.shopId()).stream().filter(t->t.number()<q.number()&&t.queuedOn().equals(q.queuedOn())&&t.state().equals("WAITING")&&(cfg.mode().equals("SHOP")||Objects.equals(t.employeeId(),q.employeeId()))).count();
        int running=(int)bookings(q.shopId()).stream().filter(o->o.serviceState().equals("IN_SERVICE")&&(cfg.mode().equals("SHOP")||Objects.equals(o.employeeId(),employee))).count();
        boolean uncertain=(point!=null&&point.unknown())||(q.state().equals("WAITING")&&allocation==null);
        return new TicketView(q.id(),shop.slug(),shop.name(),q.number(),q.state(),q.serviceName(),q.durationMinutes(),employee,employeeName,q.bookingId(),q.customerName(),privateData?q.contact():"",q.calledUntil(),ahead,running,start,start==null?null:Math.max(0,Duration.between(now(),start).toMinutes()),uncertain,q.createdAt());
    }
    @Transactional
    public Snapshot snapshot(Viewer v){lock(v.shopId());var p=project(v.shopId(),null,null);return new Snapshot(config(v.shopId()),tickets(v.shopId()).stream().map(q->view(q,p,true)).filter(t->v.employeeId()==null||Objects.equals(t.employeeId(),v.employeeId())).toList(),p.bookings().values().stream().filter(b->v.employeeId()==null||b.employeeId()==v.employeeId()).toList(),
            bookings(v.shopId()).stream().filter(b->v.employeeId()==null||b.employeeId()==v.employeeId()).map(b->new ServiceOrder(b.id(),b.serviceName(),b.employeeName(),b.customerName(),b.contact(),b.startsAt(),b.endsAt(),b.source())).toList(),
            shops.offerings(v.shopId()).stream().filter(ShopService.Offering::active).filter(o->v.employeeId()==null||schedules.eligible(v.shopId(),o.id()).stream().anyMatch(e->Objects.equals(e.id(),v.employeeId()))).toList(),
            schedules.employees(v.shopId()).stream().filter(e->v.employeeId()==null||Objects.equals(e.id(),v.employeeId())).toList());}
    @Transactional
    public List<TicketView> mine(long reader){var result=new ArrayList<TicketView>();for(long shop:db.sql("select distinct shop_id from queue_ticket where reader_id=? order by shop_id").param(reader).query(Long.class).list()){lock(shop);var p=project(shop,null,null);for(var q:db.sql("select * from queue_ticket where shop_id=? and reader_id=? order by created_at desc limit 30").params(shop,reader).query(T.class).list())result.add(view(q,p,false));}return result;}
    @Transactional
    public List<Progress> mineProgress(long reader){var result=new ArrayList<Progress>();for(long shop:db.sql("select distinct shop_id from booking where reader_id=? and source='APPOINTMENT' order by shop_id").param(reader).query(Long.class).list()){lock(shop);var p=project(shop,null,null);for(var b:bookings(shop))if(Objects.equals(b.readerId(),reader)&&b.source().equals("APPOINTMENT"))result.add(p.bookings().getOrDefault(b.id(),progress(b,b.startsAt(),b.endsAt(),0,false)));}return result;}
    @Transactional
    public TicketView byToken(UUID id,String token){var q=db.sql("select * from queue_ticket where id=?").param(id).query(T.class).optional().orElseThrow(()->ApiException.missing("号码不存在。"));if(token==null||!MessageDigest.isEqual(q.viewToken().getBytes(StandardCharsets.UTF_8),token.getBytes(StandardCharsets.UTF_8)))throw ApiException.missing("进度链接不可用。");lock(q.shopId());return view(ticket(q.shopId(),id),project(q.shopId(),null,null),false);}
    @Transactional
    public Snapshot call(Viewer v,UUID id){
        lock(v.shopId());var q=ticket(v.shopId(),id);
        if(q.state().equals("CALLED")||q.state().equals("IN_SERVICE")){staff(v,booking(v.shopId(),q.bookingId()).employeeId());return snapshot(v);}
        if(!q.state().equals("WAITING"))throw ApiException.conflict("QUEUE_CHANGED","号码状态已变化。");
        var allocation=project(v.shopId(),null,null).tickets().get(id);
        if(allocation==null || allocation.start().isAfter(minuteNow()))throw ApiException.conflict("NOT_READY","当前没有足够空档接待这个号码。");
        staff(v,allocation.employee());var member=schedules.member(v.shopId(),allocation.employee());
        UUID booking=UUID.randomUUID();var start=minuteNow();
        db.sql("insert into booking(id,shop_id,employee_id,service_id,service_name,employee_name,starts_at,ends_at,customer_name,contact,status,request_key,reader_id,source,service_state) values(?,?,?,?,?,?,?,?,?,?,'CONFIRMED',?,?,'QUEUE','CALLED')")
                .params(booking,v.shopId(),member.id(),q.serviceId(),q.serviceName(),member.name(),start,start.plusMinutes(q.durationMinutes()+5),q.customerName(),q.contact(),UUID.randomUUID(),q.readerId()).update();
        db.sql("update queue_ticket set state='CALLED',booking_id=?,called_until=? where id=?").params(booking,now().plusMinutes(5),id).update();
        return snapshot(v);
    }
    @Transactional
    public void cancelTicket(Viewer operator,Long reader,UUID id,String token){
        var q=db.sql("select * from queue_ticket where id=?").param(id).query(T.class).optional().orElseThrow(()->ApiException.missing("号码不存在。"));
        if(operator!=null){if(operator.shopId()!=q.shopId())throw ApiException.missing("号码不存在。");var t=view(q,project(q.shopId(),null,null),true);if(t.employeeId()==null && operator.employeeId()!=null)throw new ApiException(403,"FORBIDDEN","请由店主处理。");if(t.employeeId()!=null)staff(operator,t.employeeId());}
        else if(reader==null||!Objects.equals(q.readerId(),reader))throw ApiException.missing("号码不存在。");
        lock(q.shopId());q=ticket(q.shopId(),id);if(q.state().equals("CANCELLED"))return;
        if(!List.of("WAITING","CALLED").contains(q.state()))throw ApiException.conflict("CANNOT_CANCEL","号码已开始或已结束，无法取消。");
        db.sql("update queue_ticket set state='CANCELLED' where id=?").param(id).update();
        if(q.bookingId()!=null)db.sql("update booking set status='CANCELLED',execution_version=execution_version+1 where id=?").param(q.bookingId()).update();
    }
    @Transactional
    public ExtensionPreview extension(Viewer v,UUID id,int minutes){lock(v.shopId());var b=booking(v.shopId(),id);staff(v,b.employeeId());return extension(b,minutes);}
    private ExtensionPreview extension(B b,int minutes){
        if(!b.serviceState().equals("IN_SERVICE")||!b.status().equals("CONFIRMED"))throw ApiException.conflict("NOT_RUNNING","只有进行中的服务可以延时。");
        if(minutes<1||minutes>480)throw ApiException.invalid("每次延长须为1–480分钟。");
        var end=(b.expectedEndAt().isAfter(now())?b.expectedEndAt():now()).plusMinutes(minutes);var after=project(b.shopId(),b.id(),end);
        var affected=new ArrayList<Impact>();
        for(var order:bookings(b.shopId()))if(order.employeeId()==b.employeeId()&&!order.id().equals(b.id())&&order.source().equals("APPOINTMENT")&&!List.of("COMPLETED","NO_SHOW").contains(order.serviceState())){
            var p=after.bookings().get(order.id());if(p!=null&&p.estimatedStartAt()!=null&&p.estimatedStartAt().isAfter(order.startsAt().plusMinutes(1)))affected.add(new Impact(order.id(),order.customerName(),order.startsAt(),p.estimatedStartAt()));
        }
        return new ExtensionPreview(b.executionVersion(),end,affected);
    }
    @Transactional
    public Snapshot action(Viewer v,UUID id,String action,Action input){
        lock(v.shopId());var b=booking(v.shopId(),id);staff(v,b.employeeId());
        if(input==null||input.requestKey()==null)throw ApiException.invalid("缺少操作标识，请刷新。");
        String signature=id+"|"+action+"|"+input.version()+"|"+input.minutes()+"|"+input.confirmedConflict();
        var prior=db.sql("select signature from merchant_service_action where shop_id=? and request_key=?").params(v.shopId(),input.requestKey()).query(String.class).optional();
        if(prior.isPresent()){if(!prior.get().equals(signature))throw ApiException.conflict("REQUEST_KEY_REUSED","操作内容已变化。");return snapshot(v);}
        if(b.executionVersion()!=input.version())throw ApiException.conflict("SERVICE_CHANGED","服务状态已变化，请刷新。");
        if(!b.status().equals("CONFIRMED"))throw ApiException.conflict("CANCELLED","预约已取消。");
        switch(action){
            case "start" -> {
                if(b.serviceState().equals("LEGACY")&&!b.endsAt().isAfter(now()))throw ApiException.conflict("LEGACY_FINISHED","历史预约已按原时段结束，不能重新开始。");
                if(!List.of("WAITING","LEGACY","CALLED").contains(b.serviceState()))throw ApiException.conflict("CANNOT_START","服务已开始或已结束。");
                if(!b.startsAt().atZoneSameInstant(ZONE).toLocalDate().equals(day()))throw ApiException.invalid("只能开始当天的服务。");
                if(db.sql("select exists(select 1 from booking where employee_id=? and status='CONFIRMED' and service_state='IN_SERVICE')").param(b.employeeId()).query(Boolean.class).single())throw ApiException.conflict("EMPLOYEE_BUSY","请先结束这位员工上一笔服务。");
                if(db.sql("select exists(select 1 from booking where employee_id=? and id<>? and status='CONFIRMED' and service_state='CALLED')").params(b.employeeId(),b.id()).query(Boolean.class).single())throw ApiException.conflict("EMPLOYEE_CALLED","这位员工已有已叫号的顾客，请先处理该号码。");
                if(db.sql("select exists(select 1 from booking where employee_id=? and id<>? and status='CONFIRMED' and source='APPOINTMENT' and service_state in ('WAITING','LEGACY') and starts_at>=? and starts_at<? and (service_state<>'LEGACY' or ends_at>?))").params(b.employeeId(),b.id(),midnight(),b.startsAt(),now()).query(Boolean.class).single())throw ApiException.conflict("EARLIER_APPOINTMENT","请先处理这位员工前面的预约，未到店可标记过号。");
                long duration=Duration.between(b.startsAt(),b.endsAt()).toMinutes();
                if(b.source().equals("QUEUE")){
                    var q=db.sql("select * from queue_ticket where booking_id=?").param(id).query(T.class).single();duration=q.durationMinutes();
                    if(now().isAfter(q.calledUntil()) || !now().plusMinutes(duration).isBefore(b.endsAt().plusSeconds(1)))throw ApiException.conflict("CALL_EXPIRED","叫号已过期。");
                }
                if(schedules.shiftsFor(b.employeeId(),day()).stream().noneMatch(s->!now().isBefore(midnight().plusMinutes(s.startMinute()))&&now().isBefore(midnight().plusMinutes(s.endMinute()))))throw ApiException.conflict("OUTSIDE_SHIFT","当前不在员工排班内。");
                db.sql("update booking set service_state='IN_SERVICE',actual_started_at=?,expected_end_at=?,execution_version=execution_version+1 where id=?").params(now(),now().plusMinutes(duration),id).update();
                db.sql("update queue_ticket set state='IN_SERVICE' where booking_id=?").param(id).update();
            }
            case "finish" -> {
                if(!b.serviceState().equals("IN_SERVICE"))throw ApiException.conflict("NOT_RUNNING","请先开始服务，再结束。");
                db.sql("update booking set service_state='COMPLETED',actual_ended_at=?,expected_end_at=?,execution_version=execution_version+1 where id=?").params(now(),now(),id).update();
                db.sql("update queue_ticket set state='COMPLETED' where booking_id=?").param(id).update();
            }
            case "extend" -> {
                var preview=extension(b,input.minutes()==null?0:input.minutes());
                if(!preview.affected().isEmpty()&&!input.confirmedConflict())throw ApiException.conflict("EXTENSION_CONFIRM_REQUIRED","延时会影响后续预约，请查看影响并确认。");
                db.sql("update booking set expected_end_at=?,execution_version=execution_version+1 where id=?").params(preview.expectedEndAt(),id).update();
            }
            case "no-show" -> {
                if(!List.of("WAITING","LEGACY","CALLED").contains(b.serviceState())||b.startsAt().isAfter(now()))throw ApiException.conflict("CANNOT_SKIP","只能标记已到时间且尚未开始的预约。");
                db.sql("update booking set service_state='NO_SHOW',execution_version=execution_version+1 where id=?").param(id).update();db.sql("update queue_ticket set state='NO_SHOW' where booking_id=?").param(id).update();
            }
            default -> throw ApiException.invalid("未知服务操作。");
        }
        db.sql("insert into merchant_service_action(shop_id,request_key,booking_id,signature,actor,created_at) values(?,?,?,?,?,?)").params(v.shopId(),input.requestKey(),id,signature,v.username(),now()).update();
        notifyDelays(v.shopId(),input.requestKey());return snapshot(v);
    }
    private void notifyDelays(long shop,UUID event){
        var projection=project(shop,null,null);
        for(var b:bookings(shop))if(b.readerId()!=null){var p=projection.bookings().get(b.id());if(p!=null&&(p.delayed()||p.unknown())){
            String text=p.unknown()?"前序服务超时，预计时间待商家更新。原预约时间保留，请与商家联系。":"前序服务进度已更新，预计服务时间为北京时间 "+p.estimatedStartAt().atZoneSameInstant(ZONE).format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm"))+"。原预约时间保留，未自动改约。";
            db.sql("insert into merchant_service_notice(reader_id,booking_id,event_key,body,created_at) values(?,?,?,?,?) on conflict do nothing").params(b.readerId(),b.id(),event,text,now()).update();
        }}
    }
    public List<cn.shopbooking.study.TimeWindows.Window> busyForReader(long reader){
        var result=new ArrayList<cn.shopbooking.study.TimeWindows.Window>();
        for(long shop:db.sql("select distinct shop_id from booking where reader_id=? and status='CONFIRMED' order by shop_id").param(reader).query(Long.class).list()){
            var p=project(shop,null,null);
            for(var b:bookings(shop))if(Objects.equals(b.readerId(),reader)&&!List.of("COMPLETED","NO_SHOW").contains(b.serviceState())){
                var point=p.bookings().get(b.id());if(point==null)continue;
                if(point.unknown())result.add(new cn.shopbooking.study.TimeWindows.Window(now(),midnight().plusDays(1)));
                else if(point.estimatedStartAt()!=null && point.estimatedEndAt()!=null && point.estimatedEndAt().isAfter(now()))result.add(new cn.shopbooking.study.TimeWindows.Window(point.estimatedStartAt(),point.estimatedEndAt()));
            }
        }
        return result;
    }
    public List<Notice> notices(long reader){return db.sql("select id,booking_id,body,seen,created_at from merchant_service_notice where reader_id=? order by id desc limit 100").param(reader).query(Notice.class).list();}
    public void seen(long reader,long id){if(db.sql("update merchant_service_notice set seen=true where reader_id=? and id=?").params(reader,id).update()!=1)throw ApiException.missing("通知不存在。");}
}
