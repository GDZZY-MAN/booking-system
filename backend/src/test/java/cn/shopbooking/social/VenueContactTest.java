package cn.shopbooking.social;

import cn.shopbooking.account.Accounts;
import cn.shopbooking.library.Libraries;
import cn.shopbooking.library.SeatLifecycle;
import cn.shopbooking.shop.PlatformOperations;
import cn.shopbooking.web.ApiException;
import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(VenueContactTest.TimeConfig.class)
@EnabledIfEnvironmentVariable(named="SEAT_TEST_DB_URL",matches=".+")
class VenueContactTest {
    static final String SCHEMA="contact_test_"+UUID.randomUUID().toString().replace("-","");
    static final String URL=System.getenv("SEAT_TEST_DB_URL"), USER=System.getenv().getOrDefault("SEAT_TEST_DB_USER","shopbooking"), PASS=System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD","");
    @DynamicPropertySource static void database(DynamicPropertyRegistry p) throws Exception {
        try(var c=DriverManager.getConnection(URL,USER,PASS);var s=c.createStatement()){s.execute("create schema "+SCHEMA);}
        p.add("spring.datasource.url",()->URL+(URL.contains("?")?"&":"?")+"currentSchema="+SCHEMA+",public");
        p.add("spring.datasource.username",()->USER); p.add("spring.datasource.password",()->PASS);
    }
    @AfterAll static void cleanup() throws Exception {
        try(var c=DriverManager.getConnection(URL,USER,PASS);var s=c.createStatement()){s.execute("drop schema "+SCHEMA+" cascade");}
    }
    static class MutableClock extends Clock {
        Instant value=Instant.parse("2033-06-01T00:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return Clock.fixed(value,zone);}
        public Instant instant(){return value;}
    }
    @TestConfiguration static class TimeConfig { @Bean @Primary MutableClock contactClock(){return new MutableClock();} }
    @Autowired ReaderSocial social;
    @Autowired Libraries libraries;
    @Autowired PlatformOperations platform;
    @Autowired JdbcClient db;
    @Autowired MutableClock clock;
    @Autowired SeatLifecycle lifecycle;
    @Autowired org.springframework.web.context.WebApplicationContext webContext;
    @BeforeEach void reset(){clock.value=Instant.parse("2033-06-01T00:00:00Z");}
    record Fixture(long shop,String slug,long reader,UUID source){}
    record Target(long reader,long seat,UUID reservation) {ReaderSocial.Target input(){return new ReaderSocial.Target(seat,"VOICE",reservation);}}
    long reader(){return db.sql("insert into reader_account(username,password_hash) values(?,'test') returning id").param("contact-"+UUID.randomUUID()).query(Long.class).single();}
    long seat(long shop){return libraries.saveSeat(shop,null,new Libraries.SeatInput("S-"+UUID.randomUUID().toString().substring(0,8),"阅读区",false,true,true,1,1,libraries.seats(shop).size()+1)).id();}
    UUID book(long reader,long shop,long seat,String begin,String end){
        UUID id=UUID.randomUUID();
        // Existing reservations may have durations from earlier venue settings.
        db.sql("insert into seat_reservation(id,shop_id,seat_id,reader_id,seat_label,area,starts_at,ends_at,status,request_key) values(?,?,?,?,'Seat','阅读区',?,?,'RESERVED',?)")
                .params(id,shop,seat,reader,OffsetDateTime.parse(begin),OffsetDateTime.parse(end),UUID.randomUUID()).update();
        return id;
    }
    Fixture fixture(String begin,String end){
        var venue=platform.createVenue(new PlatformOperations.NewVenue("交流规则测试馆","contact-"+UUID.randomUUID()));
        long seat=seat(venue.id()), reader=reader();
        libraries.save(venue.id(),new Libraries.Settings(true,480,1320,60));
        return new Fixture(venue.id(),venue.slug(),reader,book(reader,venue.id(),seat,begin,end));
    }
    Fixture fixture(){return fixture("2033-06-02T11:00:00+08:00","2033-06-02T14:00:00+08:00");}
    Target target(Fixture f,String begin,String end){long reader=reader(),seat=seat(f.shop());return new Target(reader,seat,book(reader,f.shop(),seat,begin,end));}
    ReaderSocial.PresentSeat shown(Fixture f,Target t){return social.present(f.reader(),f.slug()).stream().filter(s->s.id()==t.seat()).findFirst().orElseThrow();}
    void hidden(Fixture f,Target t){var row=shown(f,t);assertFalse(row.available());assertFalse(row.chatEnabled());assertFalse(row.remindersEnabled());assertNull(row.reservationId());assertNull(row.nickname());assertNull(row.startsAt());assertNull(row.endsAt());assertNull(row.chatId());assertNull(row.chatStatus());}

    @Test void exactAndPartialOverlapsAreVisibleButTouchingDatesAndOtherDaysAreHidden(){
        var f=fixture();
        var exact=target(f,"2033-06-02T11:00:00+08:00","2033-06-02T14:00:00+08:00");
        var earlier=target(f,"2033-06-02T10:00:00+08:00","2033-06-02T12:00:00+08:00");
        var later=target(f,"2033-06-02T13:00:00+08:00","2033-06-02T16:00:00+08:00");
        var justBefore=target(f,"2033-06-02T09:00:00+08:00","2033-06-02T11:00:00+08:00");
        var justAfter=target(f,"2033-06-02T14:00:00+08:00","2033-06-02T17:00:00+08:00");
        var otherDay=target(f,"2033-06-03T11:00:00+08:00","2033-06-03T14:00:00+08:00");
        assertEquals(Set.of(exact.reservation(),earlier.reservation(),later.reservation()),new HashSet<>(social.present(f.reader(),f.slug()).stream().filter(ReaderSocial.PresentSeat::available).map(ReaderSocial.PresentSeat::reservationId).toList()));
        for(var t:List.of(exact,earlier,later)){
            assertTrue(shown(f,t).chatEnabled());assertFalse(shown(f,t).remindersEnabled());
            var chat=social.invite(f.reader(),f.slug(),t.input());assertEquals("PENDING",chat.status());
            assertEquals(chat.id(),social.invite(f.reader(),f.slug(),t.input()).id());
        }
        for(var t:List.of(justBefore,justAfter,otherDay)){
            hidden(f,t);
            assertEquals("RESERVATION_NOT_OVERLAPPING",assertThrows(ApiException.class,()->social.invite(f.reader(),f.slug(),t.input())).code());
        }
        var reminder=assertThrows(ApiException.class,()->social.remind(f.reader(),f.slug(),later.input()));
        assertEquals("RESERVATION_NOT_STARTED",reminder.code());
    }
    @Test void sharedSeatStillBindsTheInvitationToTheExactSelectedReservation(){
        var f=fixture();long shared=seat(f.shop()),one=reader(),two=reader();
        var first=new Target(one,shared,book(one,f.shop(),shared,"2033-06-02T11:00:00+08:00","2033-06-02T12:00:00+08:00"));
        var second=new Target(two,shared,book(two,f.shop(),shared,"2033-06-02T12:00:00+08:00","2033-06-02T14:00:00+08:00"));
        assertEquals(2,social.present(f.reader(),f.slug()).stream().filter(s->s.id()==shared&&s.available()).count());
        var chat=social.invite(f.reader(),f.slug(),second.input());
        assertTrue(social.chats(one).isEmpty());assertEquals(chat.id(),social.chats(two).getFirst().id());
        assertThrows(ApiException.class,()->social.action(one,chat.id(),"accept"));
        social.action(two,chat.id(),"accept");social.send(f.reader(),chat.id(),new ReaderSocial.Send("下午一起学习",UUID.randomUUID()));
        assertEquals(1,social.messages(two,chat.id()).size());
        assertThrows(ApiException.class,()->social.invite(f.reader(),f.slug(),new ReaderSocial.Target(first.seat(),null,UUID.randomUUID())));
    }
    @Test void cancelledEndedDisabledOrBlockedReadersCannotReceiveNewInvitations(){
        var f=fixture();
        var cancelled=target(f,"2033-06-02T11:00:00+08:00","2033-06-02T14:00:00+08:00");
        db.sql("update seat_reservation set status='CANCELLED' where id=?").param(cancelled.reservation()).update();
        hidden(f,cancelled);
        assertEquals("READER_CHANGED",assertThrows(ApiException.class,()->social.invite(f.reader(),f.slug(),cancelled.input())).code());
        var ended=target(f,"2033-06-02T11:00:00+08:00","2033-06-02T14:00:00+08:00");
        db.sql("update seat_reservation set status='COMPLETED' where id=?").param(ended.reservation()).update();hidden(f,ended);
        var disabled=target(f,"2033-06-02T11:00:00+08:00","2033-06-02T14:00:00+08:00");
        db.sql("update reader_account set enabled=false where id=?").param(disabled.reader()).update();hidden(f,disabled);
        var blocked=target(f,"2033-06-02T11:00:00+08:00","2033-06-02T14:00:00+08:00");
        db.sql("insert into reader_block(blocker_id,blocked_id) values(?,?)").params(blocked.reader(),f.reader()).update();hidden(f,blocked);
        assertEquals("CONTACT_UNAVAILABLE",assertThrows(ApiException.class,()->social.invite(f.reader(),f.slug(),blocked.input())).code());
        db.sql("update seat_reservation set status='CANCELLED' where id=?").param(f.source()).update();
        assertEquals("RESERVATION_REQUIRED",assertThrows(ApiException.class,()->social.present(f.reader(),f.slug())).code());
    }
    @Test void venuePreferenceAndReminderRulesArePreserved(){
        var f=fixture();var t=target(f,"2033-06-02T13:00:00+08:00","2033-06-02T16:00:00+08:00");
        social.preferences(t.reader(),new ReaderSocial.Preferences("安静读者",false));
        assertTrue(shown(f,t).available());assertFalse(shown(f,t).chatEnabled());
        assertEquals("CHAT_DISABLED",assertThrows(ApiException.class,()->social.invite(f.reader(),f.slug(),t.input())).code());
        var elsewhere=fixture();var outsider=target(elsewhere,"2033-06-02T13:00:00+08:00","2033-06-02T16:00:00+08:00");
        assertTrue(social.present(f.reader(),f.slug()).stream().noneMatch(s->outsider.reservation().equals(s.reservationId())));
        assertEquals("READER_CHANGED",assertThrows(ApiException.class,()->social.invite(f.reader(),f.slug(),outsider.input())).code());
        social.preferences(t.reader(),new ReaderSocial.Preferences("安静读者",true));
        clock.value=Instant.parse("2033-06-02T05:30:00Z");
        assertTrue(shown(f,t).remindersEnabled());assertNotNull(social.remind(f.reader(),f.slug(),t.input()));
    }
    @Test void preexistingCrossDateInvitationsAndMessagesAreNotRevoked(){
        var f=fixture();var t=target(f,"2033-06-03T11:00:00+08:00","2033-06-03T14:00:00+08:00");UUID chat=UUID.randomUUID();
        db.sql("insert into reader_chat(id,sender_id,recipient_id,sender_reservation,recipient_reservation,status,created_at,expires_at) values(?,?,?,?,?,'PENDING',?,?)")
                .params(chat,f.reader(),t.reader(),f.source(),t.reservation(),OffsetDateTime.parse("2033-06-01T08:00:00+08:00"),OffsetDateTime.parse("2033-06-02T14:00:00+08:00")).update();
        assertEquals(chat,social.chats(t.reader()).getFirst().id());
        assertEquals("RESERVATION_NOT_OVERLAPPING",assertThrows(ApiException.class,()->social.invite(f.reader(),f.slug(),t.input())).code());
        social.action(t.reader(),chat,"accept");social.send(f.reader(),chat,new ReaderSocial.Send("保留的历史会话",UUID.randomUUID()));
        clock.value=Instant.parse("2033-06-04T00:00:00Z");lifecycle.refresh();
        assertEquals("ACCEPTED",social.chats(f.reader()).getFirst().status());assertEquals(1,social.messages(t.reader(),chat).size());
    }
    @Test void fullTimestampsHandleMidnightAndEquivalentTimezoneOffsets(){
        var f=fixture("2033-06-02T23:00:00+08:00","2033-06-03T00:00:00+08:00");
        var overlap=target(f,"2033-06-02T15:30:00Z","2033-06-02T16:00:00Z");
        var boundary=target(f,"2033-06-03T00:00:00+08:00","2033-06-03T01:00:00+08:00");
        assertTrue(shown(f,overlap).available());assertNotNull(social.invite(f.reader(),f.slug(),overlap.input()));
        hidden(f,boundary);assertEquals("RESERVATION_NOT_OVERLAPPING",assertThrows(ApiException.class,()->social.invite(f.reader(),f.slug(),boundary.input())).code());
    }
    @Test void directHttpInvitationCannotBypassTheOverlapCheck() throws Exception {
        var f=fixture();var t=target(f,"2033-06-03T11:00:00+08:00","2033-06-03T14:00:00+08:00");
        var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(webContext).build();
        var security=org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        security.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(new Accounts.Viewer(0,null,"contact-test","READER",f.reader()),null,List.of()));
        org.springframework.security.core.context.SecurityContextHolder.setContext(security);
        try {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/reader/social/venues/"+f.slug()+"/invitations")
                    .contentType("application/json").content("{\"seatId\":"+t.seat()+",\"reservationId\":\""+t.reservation()+"\"}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isConflict())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("RESERVATION_NOT_OVERLAPPING"));
            assertTrue(social.chats(f.reader()).isEmpty());
        } finally {org.springframework.security.core.context.SecurityContextHolder.clearContext();}
    }
}
