package cn.shopbooking.study;

import cn.shopbooking.library.*;
import cn.shopbooking.social.ReaderSocial;
import cn.shopbooking.shop.PlatformOperations;
import cn.shopbooking.web.ApiException;
import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(StudyIntegrationTest.TimeConfig.class)
@EnabledIfEnvironmentVariable(named="SEAT_TEST_DB_URL",matches=".+")
class StudyIntegrationTest {
    static final String SCHEMA="study_test_"+UUID.randomUUID().toString().replace("-","");
    static final String URL=System.getenv("SEAT_TEST_DB_URL");
    static final String USER=System.getenv().getOrDefault("SEAT_TEST_DB_USER","shopbooking");
    static final String PASS=System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD","");
    @DynamicPropertySource static void database(DynamicPropertyRegistry p) throws Exception {
        try(var c=DriverManager.getConnection(URL,USER,PASS);var s=c.createStatement()){s.execute("create schema "+SCHEMA);}
        p.add("spring.datasource.url",()->URL+(URL.contains("?")?"&":"?")+"currentSchema="+SCHEMA+",public");
        p.add("spring.datasource.username",()->USER);p.add("spring.datasource.password",()->PASS);
    }
    @AfterAll static void cleanup() throws Exception {try(var c=DriverManager.getConnection(URL,USER,PASS);var s=c.createStatement()){s.execute("drop schema "+SCHEMA+" cascade");}}
    static class MutableClock extends Clock {
        volatile Instant instant=Instant.parse("2030-06-03T00:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId z){return Clock.fixed(instant,z);}public Instant instant(){return instant;}
    }
    @TestConfiguration static class TimeConfig {@Bean @Primary MutableClock studyClock(){return new MutableClock();}}
    @Autowired StudyRecruitments recruitment;@Autowired StudyPartners study;@Autowired StudyGroups groups;@Autowired Libraries libraries;@Autowired SeatReservations seats;
    @Autowired PlatformOperations platform;@Autowired ReaderSocial social;@Autowired JdbcClient db;@Autowired MutableClock clock;
    @BeforeEach void resetClock(){clock.instant=Instant.parse("2030-06-03T00:00:00Z");db.sql("update library set published=false").update();}
    long reader(String goal) {
        long r=db.sql("insert into reader_account(username,password_hash) values(?, 'unused-test-hash') returning id").param("study-"+UUID.randomUUID()).query(Long.class).single();
        study.save(r,new StudyPartners.Profile(null,"测试同学",List.of(goal),List.of(),true,study.week(),480,1320,List.of()));return r;
    }
    record Fixture(String slug,long shop,List<Long> ids){}
    Fixture venue(){String slug="study-"+UUID.randomUUID();var v=platform.createVenue(new PlatformOperations.NewVenue("测试空间",slug));var ids=new ArrayList<Long>();
        for(int i=1;i<=6;i++)ids.add(libraries.saveSeat(v.id(),null,new Libraries.SeatInput("A"+i,"学习区",false,true,true,1,1,i)).id());
        libraries.save(v.id(),new Libraries.Settings(true,480,1320,60));return new Fixture(slug,v.id(),ids);}
    StudyGroups.Group group(long a,long b){var g=groups.create(a,"共同学习",null);groups.join(b,g.joinToken());return groups.approve(a,g.id(),study.publicId(b),true);}
    StudyGroups.Group select(long a,StudyGroups.Group g){var p=groups.plans(a,g.id()).getFirst();return groups.select(a,g.id(),new StudyGroups.Selection(g.version(),p.slug(),p.startsAt(),p.seatIds()));}
    int booked(UUID id){return db.sql("select count(*) from seat_reservation where group_id=?").param(id).query(Integer.class).single();}
    @Test void matchingRequiresCurrentConsentGoalsAndSharedTimeAndChatRequiresAcceptance(){
        long a=reader("六级"),b=reader("六级"),other=reader("编程");
        assertTrue(study.candidates(a).stream().anyMatch(c->c.publicId().equals(study.publicId(b)))) ;
        assertTrue(study.candidates(a).stream().noneMatch(c->c.publicId().equals(study.publicId(other))));
        UUID chat=study.invite(a,study.publicId(b));assertEquals(chat,study.invite(a,study.publicId(b)));
        assertEquals("STUDY",social.chats(b).stream().filter(c->c.id().equals(chat)).findFirst().orElseThrow().context());
        assertThrows(ApiException.class,()->social.send(a,chat,new ReaderSocial.Send("你好",UUID.randomUUID())));
        assertThrows(ApiException.class,()->social.messages(other,chat));
        social.action(b,chat,"accept");social.send(a,chat,new ReaderSocial.Send("一起学",UUID.randomUUID()));assertEquals(1,social.messages(b,chat).size());
        social.action(b,chat,"block");assertTrue(study.candidates(a).stream().noneMatch(c->c.publicId().equals(study.publicId(b))));
    }
    @Test void fullGroupBooksOnceAndPersonalCancellationDoesNotCancelPartners(){
        venue();long a=reader("数学"),b=reader("数学"),c=reader("数学");var g=group(a,b);groups.join(c,g.joinToken());g=groups.approve(a,g.id(),study.publicId(c),true);g=select(a,g);
        assertEquals(0,booked(g.id()));groups.confirm(a,g.id(),g.version());groups.confirm(b,g.id(),g.version());assertEquals(0,booked(g.id()));
        assertEquals("BOOKED",groups.confirm(c,g.id(),g.version()).state());assertEquals(3,booked(g.id()));
        assertEquals("BOOKED",groups.confirm(c,g.id(),g.version()).state());assertEquals(3,booked(g.id()));
        var personal=seats.mine(c).getFirst();assertEquals(g.id(),personal.groupId());seats.readerAction(c,personal.id(),"cancel");
        assertEquals("RESERVED",seats.mine(a).getFirst().status());assertEquals("RESERVED",seats.mine(b).getFirst().status());
    }
    @Test void stolenSeatAbortsEntireGroupAndReleasesAllConfirmations(){
        var v=venue();long a=reader("考研"),b=reader("考研"),outsider=reader("考研");var g=select(a,group(a,b));
        groups.confirm(a,g.id(),g.version());var assigned=g.assignments().getFirst();seats.create(outsider,v.slug(),new SeatReservations.Create(assigned.seatId(),assigned.startsAt(),UUID.randomUUID()));
        var failed=groups.confirm(b,g.id(),g.version());assertEquals("DRAFT",failed.state());assertEquals(0,booked(g.id()));assertTrue(failed.members().stream().noneMatch(StudyGroups.Member::confirmed));
    }
    @Test void timetableRevisionInvalidatesConsentAndCurrentWeekExpiryRemovesMatching(){
        venue();long a=reader("数学"),b=reader("数学");var g=select(a,group(a,b));groups.confirm(a,g.id(),g.version());
        var p=study.profile(b);study.save(b,new StudyPartners.Profile(p.publicId(),p.nickname(),p.goals(),p.venueSlugs(),true,p.weekStart(),p.dayStart(),p.dayEnd(),List.of(new StudyPartners.Busy(1,540,600,"COURSE","数学"))));
        assertEquals("DRAFT",groups.get(a,g.id()).state());assertThrows(ApiException.class,()->groups.confirm(b,g.id(),g.version()));
        assertTrue(study.free(b).stream().noneMatch(w->w.startsAt().isBefore(OffsetDateTime.parse("2030-06-03T10:15:00+08:00"))&&w.endsAt().isAfter(OffsetDateTime.parse("2030-06-03T08:45:00+08:00"))));
        clock.instant=clock.instant.plus(Duration.ofDays(7));assertTrue(study.candidates(a).isEmpty());assertTrue(study.free(b).isEmpty());
    }
    @Test void expiredPlanDisabledAccountAndUnacceptedInvitationCannotCommit(){
        venue();long a=reader("英语"),b=reader("英语"),outsider=reader("英语");
        UUID chat=study.invite(a,study.publicId(b));social.action(b,chat,"accept");var invite=groups.create(a,"邀请组队",chat);
        assertThrows(ApiException.class,()->groups.approve(a,invite.id(),study.publicId(b),true));groups.request(b,invite.id());groups.approve(a,invite.id(),study.publicId(b),true);
        assertThrows(ApiException.class,()->groups.get(outsider,invite.id()));assertThrows(ApiException.class,()->groups.plans(b,invite.id()));
        var g=select(a,groups.get(a,invite.id()));clock.instant=clock.instant.plus(Duration.ofMinutes(16));assertEquals("DRAFT",groups.confirm(b,g.id(),g.version()).state());assertEquals(0,booked(g.id()));
        g=select(a,groups.get(a,g.id()));groups.confirm(a,g.id(),g.version());db.sql("update reader_account set enabled=false where id=?").param(b).update();assertEquals("DRAFT",groups.confirm(b,g.id(),g.version()).state());assertEquals(0,booked(g.id()));
    }
    @Test void twoGroupsRacingForTheSameSeatsProduceExactlyOneCompleteGroup() throws Exception {
        venue();long a=reader("六级"),b=reader("六级"),c=reader("六级"),d=reader("六级");var first=select(a,group(a,b));var second=select(c,group(c,d));
        assertEquals(first.assignments().getFirst().seatId(),second.assignments().getFirst().seatId());groups.confirm(a,first.id(),first.version());groups.confirm(c,second.id(),second.version());
        var start=new CountDownLatch(1);try(var pool=Executors.newFixedThreadPool(2)) {
            var one=pool.submit(()->{start.await();return groups.confirm(b,first.id(),first.version()).state();});var two=pool.submit(()->{start.await();return groups.confirm(d,second.id(),second.version()).state();});start.countDown();
            var states=List.of(one.get(10,TimeUnit.SECONDS),two.get(10,TimeUnit.SECONDS));assertEquals(1,states.stream().filter("BOOKED"::equals).count());assertEquals(2,booked(first.id())+booked(second.id()));
        }
    }
    @Test void databaseFailureAfterFirstInsertRollsBackEveryBooking() {
        venue();long a=reader("物理"),b=reader("物理");var g=select(a,group(a,b));groups.confirm(a,g.id(),g.version());
        db.sql("create function reject_study_insert() returns trigger language plpgsql as $$ begin if new.reader_id="+b+" then raise exception 'injected test failure'; end if; return new; end $$").update();
        db.sql("create trigger reject_study_insert before insert on seat_reservation for each row execute function reject_study_insert()").update();
        try {assertThrows(org.springframework.dao.DataAccessException.class,()->groups.confirm(b,g.id(),g.version()));assertEquals(0,booked(g.id()));assertTrue(seats.mine(a).isEmpty());assertTrue(seats.mine(b).isEmpty());}
        finally {db.sql("drop trigger reject_study_insert on seat_reservation").update();db.sql("drop function reject_study_insert()").update();}
        assertEquals("BOOKED",groups.confirm(b,g.id(),g.version()).state());assertEquals(2,booked(g.id()));
    }
    @Test void createRetryReturnsSameGroupAndChangedPayloadIsRejected() {
        long a=reader("数学");UUID key=UUID.randomUUID();var first=groups.create(a,"一次创建",null,key);
        assertEquals(first.id(),groups.create(a,"一次创建",null,key).id());
        assertEquals("REQUEST_KEY_REUSED",assertThrows(ApiException.class,()->groups.create(a,"改名",null,key)).code());
    }
    StudyGroups.Group propose(long a,StudyGroups.Group g) {
        return groups.proposeTime(a,g.id(),new StudyGroups.TimeSelection(g.activity().version(),OffsetDateTime.parse("2030-06-03T09:00:00+08:00")));
    }
    @Test void timeOnlyActivityRequiresEveryoneAndNeverCreatesSeats() {
        long a=reader("散步"),b=reader("散步"),outsider=reader("散步");var g=propose(a,group(a,b));
        assertThrows(ApiException.class,()->groups.confirmTime(outsider,g.id(),g.activity().version()));
        var first=groups.confirmTime(a,g.id(),g.activity().version());assertEquals("PROPOSED",first.activity().state());assertTrue(groups.arrangements(a).isEmpty());
        var done=groups.confirmTime(b,g.id(),g.activity().version());assertEquals("CONFIRMED",done.activity().state());assertFalse(done.activity().conflict());
        assertEquals(0,booked(g.id()));assertEquals(1,groups.arrangements(a).size());assertFalse(groups.arrangements(a).getFirst().conflict());
        assertEquals("CONFIRMED",groups.confirmTime(b,g.id(),g.activity().version()).activity().state());
        assertFalse(TimeWindows.contains(study.free(a),done.activity().startsAt(),done.activity().endsAt()));
        assertThrows(ApiException.class,()->groups.settings(b,g.id(),new StudyGroups.ActivitySettings(done.activity().version(),"改时间",60,study.week())));
    }
    @Test void joiningBeforeTimetableConfirmationDoesNotInventFreeTime() {
        long a=reader("作业");long b=db.sql("insert into reader_account(username,password_hash) values(?,'test') returning id").param("unready-"+UUID.randomUUID()).query(Long.class).single();
        var g=groups.create(a,"朋友约时间",null);groups.join(b,g.joinToken());g=groups.approve(a,g.id(),study.publicId(b),true);
        assertTrue(g.common().isEmpty());assertTrue(g.members().stream().anyMatch(m->!m.timetableReady()));
        final var unready=g;assertThrows(ApiException.class,()->propose(a,unready));
        var p=study.profile(b);study.save(b,new StudyPartners.Profile(p.publicId(),p.nickname(),List.of(),List.of(),false,study.week(),480,1320,List.of()));
        assertFalse(groups.get(a,g.id()).common().isEmpty());
    }
    @Test void weeklyTimetablesAreIndependentAndNextWeekRequiresItsOwnConfirmation() {
        long a=reader("数学"),b=reader("数学");var week=study.week();var p=study.profile(a);
        study.save(a,new StudyPartners.Profile(p.publicId(),p.nickname(),p.goals(),p.venueSlugs(),false,week.plusWeeks(1),600,1080,List.of(new StudyPartners.Busy(1,600,660,"COURSE","下周课程"))));
        assertTrue(study.profile(a,week).busy().isEmpty());assertEquals(480,study.profile(a,week).dayStart());assertEquals(1,study.profile(a,week.plusWeeks(1)).busy().size());
        var g=group(a,b);g=groups.settings(a,g.id(),new StudyGroups.ActivitySettings(g.activity().version(),"小组复习",60,week.plusWeeks(1)));
        assertTrue(g.common().isEmpty());assertFalse(g.members().stream().filter(m->!m.mine()).findFirst().orElseThrow().timetableReady());
        var pb=study.profile(b);study.save(b,new StudyPartners.Profile(pb.publicId(),pb.nickname(),pb.goals(),pb.venueSlugs(),false,week.plusWeeks(1),480,1320,List.of()));
        assertFalse(groups.get(a,g.id()).common().isEmpty());
    }
    @Test void profileRevisionResetsProposedTimeButPreservesConfirmedAgreementWithWarning() {
        long a=reader("数学"),b=reader("数学");var g=propose(a,group(a,b));groups.confirmTime(a,g.id(),g.activity().version());
        var p=study.profile(b);study.save(b,p);var reset=groups.get(a,g.id());assertEquals("DRAFT",reset.activity().state());assertTrue(reset.members().stream().noneMatch(StudyGroups.Member::timeConfirmed));
        g=propose(a,reset);groups.confirmTime(a,g.id(),g.activity().version());groups.confirmTime(b,g.id(),g.activity().version());
        study.save(b,new StudyPartners.Profile(p.publicId(),p.nickname(),p.goals(),p.venueSlugs(),false,study.week(),480,1320,List.of(new StudyPartners.Busy(1,540,600,"PERSONAL","临时有事"))));
        var saved=groups.get(a,g.id());assertEquals("CONFIRMED",saved.activity().state());assertTrue(saved.activity().conflict());assertEquals(1,groups.arrangements(a).size());
    }
    @Test void decliningPreservesOthersAndChangingDurationClearsEveryConfirmation() {
        long a=reader("讨论"),b=reader("讨论");var g=propose(a,group(a,b));groups.confirmTime(a,g.id(),g.activity().version());
        var reset=groups.declineTime(b,g.id(),g.activity().version());assertEquals("PROPOSED",reset.activity().state());assertNotNull(reset.activity().startsAt());
        assertTrue(reset.members().stream().filter(m->m.publicId().equals(study.publicId(a))).findFirst().orElseThrow().timeConfirmed());
        assertEquals("CONFIRMED",groups.confirmTime(b,g.id(),reset.activity().version()).activity().state());
        var changed=groups.settings(a,g.id(),new StudyGroups.ActivitySettings(reset.activity().version(),"小组讨论",90,study.week()));assertEquals(90,changed.activity().durationMinutes());
        assertTrue(changed.members().stream().noneMatch(StudyGroups.Member::timeConfirmed));
    }
    @Test void confirmedTimeCanBookSeatsAndCancellingSeatKeepsActivity() {
        venue();long a=reader("学习"),b=reader("学习");var g=propose(a,group(a,b));groups.confirmTime(a,g.id(),g.activity().version());g=groups.confirmTime(b,g.id(),g.activity().version());
        var plan=groups.plans(a,g.id()).getFirst();assertEquals(g.activity().startsAt().toInstant(),plan.startsAt().toInstant());assertEquals(g.activity().endsAt().toInstant(),plan.endsAt().toInstant());
        g=groups.select(a,g.id(),new StudyGroups.Selection(g.version(),plan.slug(),plan.startsAt(),plan.seatIds()));groups.confirm(a,g.id(),g.version());g=groups.confirm(b,g.id(),g.version());
        assertEquals("BOOKED",g.state());assertEquals("CONFIRMED",g.activity().state());assertFalse(g.activity().conflict());
        seats.readerAction(a,seats.mine(a).getFirst().id(),"cancel");assertEquals("CONFIRMED",groups.get(a,g.id()).activity().state());assertEquals(1,groups.arrangements(a).size());
    }
    @Test void closingTimeOnlyGroupCancelsArrangementAndReleasesAvailability() {
        long a=reader("学习"),b=reader("学习");var g=propose(a,group(a,b));groups.confirmTime(a,g.id(),g.activity().version());var done=groups.confirmTime(b,g.id(),g.activity().version());
        groups.leave(a,g.id());assertEquals("CANCELLED",groups.arrangements(a).getFirst().state());assertTrue(TimeWindows.contains(study.free(a),done.activity().startsAt(),done.activity().endsAt()));
    }
    @Test void overlappingTimeAgreementsAreAdvisoryAndNeverCreateSeatBookings() {
        long a=reader("学习"),b=reader("学习");var one=propose(a,group(a,b));var two=propose(a,group(a,b));
        groups.confirmTime(a,one.id(),one.activity().version());groups.confirmTime(a,two.id(),two.activity().version());groups.confirmTime(b,one.id(),one.activity().version());
        var done=groups.confirmTime(b,two.id(),two.activity().version());assertEquals("CONFIRMED",done.activity().state());assertTrue(done.activity().conflict());assertEquals(2,groups.arrangements(a).size());assertEquals(0,booked(two.id()));
    }

    @Test void singleMemberCanConfirmAndMembershipChangesPreserveExistingAnswers() {
        long a=reader("六级"),b=reader("六级"),c=reader("六级");
        var start=OffsetDateTime.parse("2030-06-04T10:00:00+08:00");
        var g=recruitment.publish(a,recruitmentInput(UUID.randomUUID(),0,"逐个确认",start,3));UUID id=g.id();int version=g.activity().version();
        g=groups.confirmTime(a,id,version);assertEquals("PROPOSED",g.activity().state());assertFalse(g.activity().conflict());assertTrue(g.members().getFirst().timeConfirmed());
        groups.applyRecruit(b,id,1);groups.applyRecruit(c,id,1);
        g=groups.approve(a,id,study.publicId(b),true);assertEquals(version,g.activity().version());assertTrue(g.members().stream().filter(StudyGroups.Member::mine).findFirst().orElseThrow().timeConfirmed());
        g=groups.confirmTime(b,id,version);assertEquals("CONFIRMED",g.activity().state());assertEquals("OPEN",g.recruitment().state());
        g=groups.approve(a,id,study.publicId(c),true);assertEquals("PROPOSED",g.activity().state());assertEquals(2,g.members().stream().filter(StudyGroups.Member::timeConfirmed).count());
        g=groups.confirmTime(c,id,version);assertEquals("CONFIRMED",g.activity().state());
        g=groups.declineTime(b,id,version);assertEquals("PROPOSED",g.activity().state());assertEquals(2,g.members().stream().filter(StudyGroups.Member::timeConfirmed).count());
        groups.leave(b,id);assertEquals("CONFIRMED",groups.get(a,id).activity().state());
        groups.leave(c,id);g=groups.get(a,id);assertEquals("PROPOSED",g.activity().state());assertTrue(g.members().getFirst().timeConfirmed());assertEquals(0,booked(id));
    }

    @Test void recruitmentCopyAndStatusEditsPreserveConfirmationsAndPendingApplications() {
        long a=reader("六级"),b=reader("六级"),c=reader("六级");var start=OffsetDateTime.parse("2030-06-04T10:00:00+08:00");
        var g=recruitment.publish(a,recruitmentInput(UUID.randomUUID(),0,"原介绍",start,3));UUID id=g.id();
        groups.applyRecruit(b,id,1);groups.approve(a,id,study.publicId(b),true);groups.applyRecruit(c,id,1);
        int version=g.activity().version();groups.confirmTime(a,id,version);groups.confirmTime(b,id,version);
        g=recruitment.update(a,id,new StudyRecruitments.Input(null,1,"新标题","新目标","新介绍",start,start.plusHours(1),4));
        assertEquals(version,g.activity().version());assertEquals("CONFIRMED",g.activity().state());assertEquals(2,g.members().stream().filter(StudyGroups.Member::timeConfirmed).count());
        g=recruitment.status(a,id,new StudyRecruitments.Status(2,false));assertEquals("CONFIRMED",g.activity().state());
        g=groups.approve(a,id,study.publicId(c),true);assertEquals("PROPOSED",g.activity().state());assertEquals(2,g.members().stream().filter(StudyGroups.Member::timeConfirmed).count());
    }

    @Test void configuredCreateRetriesDoNotResetAgreementsAndChangedRequestsAreRejected() {
        long a=reader("学习"),b=reader("学习");UUID key=UUID.randomUUID();var g=groups.createConfigured(a,"组队",null,key,"复习",60,study.week());
        groups.join(b,g.joinToken());g=groups.approve(a,g.id(),study.publicId(b),true);g=propose(a,g);groups.confirmTime(a,g.id(),g.activity().version());groups.confirmTime(b,g.id(),g.activity().version());
        var retried=groups.createConfigured(a,"组队",null,key,"复习",60,study.week());assertEquals("CONFIRMED",retried.activity().state());
        assertThrows(ApiException.class,()->groups.createConfigured(a,"组队",null,key,"复习",90,study.week()));
    }
    @Test void changingAnotherWeeksTimetableDoesNotResetThisWeeksProposal() {
        long a=reader("学习"),b=reader("学习");var g=propose(a,group(a,b));groups.confirmTime(a,g.id(),g.activity().version());var p=study.profile(a);
        study.save(a,new StudyPartners.Profile(p.publicId(),p.nickname(),p.goals(),p.venueSlugs(),false,study.week().plusWeeks(1),480,1320,List.of()));
        var current=groups.get(a,g.id());assertEquals("PROPOSED",current.activity().state());assertTrue(current.members().stream().filter(StudyGroups.Member::mine).findFirst().orElseThrow().timeConfirmed());
    }

    @Test void pendingApplicantsCannotResetAnAgreedTimeByWithdrawing() {
        long a=reader("学习"),b=reader("学习"),c=reader("学习");var g=propose(a,group(a,b));groups.confirmTime(a,g.id(),g.activity().version());g=groups.confirmTime(b,g.id(),g.activity().version());
        g=groups.get(a,g.id());groups.join(c,g.joinToken());var pending=groups.get(c,g.id());assertNull(pending.activity().startsAt());assertTrue(pending.common().isEmpty());
        groups.leave(c,g.id());assertEquals("CONFIRMED",groups.get(a,g.id()).activity().state());
        groups.join(c,g.joinToken());groups.approve(a,g.id(),study.publicId(c),false);assertEquals("CONFIRMED",groups.get(a,g.id()).activity().state());
    }


    StudyRecruitments.Input recruitmentInput(UUID key,int version,String title,OffsetDateTime start,int capacity) {
        return new StudyRecruitments.Input(key,version,title,"六级","一起练习，不填写联系方式",start,start.plusHours(1),capacity);
    }
    @Test void recruitmentIsPrivateUntilPublishedAndLegacyGroupsKeepTheirKind() {
        long a=reader("六级"),b=reader("六级");var privateGroup=groups.create(a,"朋友讨论",null);
        assertEquals("FRIENDS",privateGroup.kind());assertNull(privateGroup.recruitment());
        assertThrows(ApiException.class,()->recruitment.detail(b,privateGroup.id()));
        var start=OffsetDateTime.parse("2030-06-04T10:00:00+08:00");var input=recruitmentInput(UUID.randomUUID(),0,"公开六级招募",start,3);
        var g=recruitment.publish(a,input);assertEquals("PARTNER",g.kind());assertNotNull(g.recruitment());
        assertEquals(g.id(),recruitment.publish(a,input).id());
        assertTrue(recruitment.list(b,"公开六级招募",study.week(),true,0).items().stream().anyMatch(c->c.id().equals(g.id())));
        assertEquals("",recruitment.detail(b,g.id()).membership());
        assertThrows(ApiException.class,()->groups.get(b,g.id()));
        assertThrows(ApiException.class,()->groups.join(b,g.joinToken()));
    }
    @Test void recruitmentRescheduleInvalidatesConfirmationsAndPendingApplications() {
        long a=reader("六级"),b=reader("六级"),c=reader("六级");
        var first=OffsetDateTime.parse("2030-06-04T10:00:00+08:00");
        var g=recruitment.publish(a,recruitmentInput(UUID.randomUUID(),0,"可改期",first,3));
        groups.applyRecruit(b,g.id(),1);groups.applyRecruit(c,g.id(),1);
        g=groups.approve(a,g.id(),study.publicId(b),true);
        int oldActivity=g.activity().version();groups.confirmTime(a,g.id(),oldActivity);g=groups.confirmTime(b,g.id(),oldActivity);
        assertEquals("CONFIRMED",g.activity().state());
        g=recruitment.update(a,g.id(),recruitmentInput(null,1,"可改期",first.plusDays(1),3));final UUID id=g.id();
        assertEquals("PROPOSED",g.activity().state());assertTrue(g.members().stream().noneMatch(StudyGroups.Member::timeConfirmed));
        assertThrows(ApiException.class,()->groups.confirmTime(b,id,oldActivity));
        assertThrows(ApiException.class,()->groups.approve(a,id,study.publicId(c),true));
        assertThrows(ApiException.class,()->groups.applyRecruit(c,id,1));
        assertTrue(groups.arrangements(a).stream().noneMatch(r->r.id().equals(id)));
        groups.applyRecruit(c,id,2);g=groups.approve(a,id,study.publicId(c),true);
        assertEquals(3,g.members().stream().filter(m->m.state().equals("JOINED")).count());
        assertEquals(first.plusDays(1).toInstant(),g.activity().startsAt().toInstant());
    }
    @Test void recruitmentRejectsConflictsAndPauseButAllowsOnlyOwnerToEdit() {
        long a=reader("六级"),b=reader("六级");var start=OffsetDateTime.parse("2030-06-04T10:00:00+08:00");
        var g=recruitment.publish(a,recruitmentInput(UUID.randomUUID(),0,"审核与暂停",start,2));UUID id=g.id();
        assertThrows(ApiException.class,()->recruitment.update(b,id,recruitmentInput(null,1,"越权",start,2)));
        study.save(b,new StudyPartners.Profile(null,"测试同学",List.of("六级"),List.of(),false,study.week(),480,1320,List.of(new StudyPartners.Busy(2,540,720,"PERSONAL","有事"))));
        assertFalse(recruitment.detail(b,id).available());assertThrows(ApiException.class,()->groups.applyRecruit(b,id,1));
        assertTrue(recruitment.list(b,"审核与暂停",study.week(),true,0).items().isEmpty());
        recruitment.status(a,id,new StudyRecruitments.Status(1,false));assertThrows(ApiException.class,()->recruitment.detail(b,id));
        assertThrows(ApiException.class,()->groups.applyRecruit(b,id,1));
        recruitment.status(a,id,new StudyRecruitments.Status(1,true));assertEquals("OPEN",recruitment.detail(b,id).state());
    }
    @Test void recruitmentLastPlaceCannotBeApprovedTwiceAndDuplicateApplyIsIdempotent() {
        long a=reader("六级"),b=reader("六级"),c=reader("六级");
        var g=recruitment.publish(a,recruitmentInput(UUID.randomUUID(),0,"最后名额",OffsetDateTime.parse("2030-06-04T10:00:00+08:00"),2));UUID id=g.id();
        groups.applyRecruit(b,id,1);groups.applyRecruit(b,id,1);groups.applyRecruit(c,id,1);
        assertEquals(3,groups.get(a,id).members().size());groups.approve(a,id,study.publicId(b),true);
        assertThrows(ApiException.class,()->groups.approve(a,id,study.publicId(c),true));assertEquals("FULL",recruitment.detail(c,id).state());
        assertTrue(recruitment.list(c,"最后名额",study.week(),false,0).items().isEmpty());
    }

    @Test void recruitmentConcurrentApprovalsRespectLastPlaceAndRejectBookedEdits() throws Exception {
        long a=reader("六级"),b=reader("六级"),c=reader("六级");
        var start=OffsetDateTime.parse("2030-06-04T10:00:00+08:00");
        var g=recruitment.publish(a,recruitmentInput(UUID.randomUUID(),0,"并发审核",start,2));UUID id=g.id();
        groups.applyRecruit(b,id,1);groups.applyRecruit(c,id,1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var gate=new CountDownLatch(1);var results=new ArrayList<Future<Boolean>>();
            for(long target:List.of(b,c)) results.add(pool.submit(()->{gate.await();try {groups.approve(a,id,study.publicId(target),true);return true;}catch(ApiException e){if(!e.code().equals("GROUP_FULL"))throw e;return false;}}));
            gate.countDown();int succeeded=0;for(var r:results)if(r.get(10,TimeUnit.SECONDS))succeeded++;
            assertEquals(1,succeeded);assertEquals(2,groups.get(a,id).members().stream().filter(m->m.state().equals("JOINED")).count());
        }
        db.sql("update study_group set state='BOOKED' where id=?").param(id).update();
        assertThrows(ApiException.class,()->recruitment.update(a,id,recruitmentInput(null,1,"不能改期",start.plusDays(1),2)));
        assertThrows(ApiException.class,()->recruitment.status(a,id,new StudyRecruitments.Status(1,true)));
    }

    @Test void recruitmentWithoutTimetableCanPublishApplyAndConfirmWithPersonalWarnings() {
        long a=db.sql("insert into reader_account(username,password_hash) values(?, 'unused-test-hash') returning id").param("no-timetable-"+UUID.randomUUID()).query(Long.class).single();
        long b=db.sql("insert into reader_account(username,password_hash) values(?, 'unused-test-hash') returning id").param("no-timetable-"+UUID.randomUUID()).query(Long.class).single();
        var start=OffsetDateTime.parse("2030-06-04T07:00:00+08:00");
        var g=recruitment.publish(a,recruitmentInput(UUID.randomUUID(),0,"无需课表",start,3));UUID id=g.id();
        assertFalse(g.scheduleWarnings().isEmpty());assertTrue(recruitment.detail(b,id).available());assertFalse(recruitment.detail(b,id).scheduleMatches());
        assertFalse(recruitment.detail(b,id).scheduleWarnings().isEmpty());
        groups.applyRecruit(b,id,1);g=groups.approve(a,id,study.publicId(b),true);
        assertFalse(g.activity().conflict());
        groups.confirmTime(a,id,g.activity().version());g=groups.confirmTime(b,id,g.activity().version());
        assertEquals("CONFIRMED",g.activity().state());assertFalse(g.activity().conflict());
        assertTrue(groups.arrangements(a).stream().anyMatch(r->r.id().equals(id) && !r.conflict()));
    }
    @Test void recruitmentCourseConflictOnlyWarnsButActualReservationsStillBlock() {
        long a=reader("六级"),b=reader("六级");
        var course=List.of(new StudyPartners.Busy(2,540,720,"COURSE","英语课"));
        for(long r:List.of(a,b))study.save(r,new StudyPartners.Profile(null,"测试同学",List.of("六级"),List.of(),false,study.week(),480,1320,course));
        var start=OffsetDateTime.parse("2030-06-04T10:00:00+08:00");
        var g=recruitment.publish(a,recruitmentInput(UUID.randomUUID(),0,"课程仅提醒",start,3));UUID id=g.id();
        assertTrue(g.scheduleWarnings().stream().anyMatch(w->w.contains("课程")));
        assertTrue(recruitment.detail(b,id).available());assertFalse(recruitment.detail(b,id).scheduleMatches());
        var check=recruitment.check(b,new StudyRecruitments.Check(null,start,start.plusHours(1)));assertTrue(check.available());assertFalse(check.scheduleWarnings().isEmpty());
        groups.applyRecruit(b,id,1);g=groups.approve(a,id,study.publicId(b),true);
        groups.confirmTime(a,id,g.activity().version());g=groups.confirmTime(b,id,g.activity().version());assertEquals("CONFIRMED",g.activity().state());
        var conflict=recruitmentInput(UUID.randomUUID(),0,"真实活动冲突",start,3);
        assertThrows(ApiException.class,()->recruitment.publish(b,conflict));
        groups.leave(a,id);
        var venue=venue();seats.create(b,venue.slug(),new SeatReservations.Create(venue.ids().getFirst(),start,UUID.randomUUID()));
        assertFalse(recruitment.check(b,new StudyRecruitments.Check(null,start,start.plusHours(1))).available());
        assertThrows(ApiException.class,()->recruitment.publish(b,conflict));
    }
}
