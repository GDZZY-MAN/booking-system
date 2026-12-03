package cn.shopbooking.booking;

import cn.shopbooking.account.Accounts;
import cn.shopbooking.schedule.ScheduleService;
import cn.shopbooking.shop.ShopService;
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
@Import(ServiceIntervalsTest.TimeConfig.class)
@EnabledIfEnvironmentVariable(named="SEAT_TEST_DB_URL", matches=".+")
class ServiceIntervalsTest {
    static final String SCHEMA = "interval_test_" + UUID.randomUUID().toString().replace("-", "");
    static final String URL = System.getenv("SEAT_TEST_DB_URL"), USER = System.getenv().getOrDefault("SEAT_TEST_DB_USER", "shopbooking"), PASS = System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD", "");
    static final LocalDate DAY = LocalDate.parse("2030-06-03");
    @DynamicPropertySource static void database(DynamicPropertyRegistry p) throws Exception {
        try (var c=DriverManager.getConnection(URL,USER,PASS); var s=c.createStatement()) { s.execute("create schema " + SCHEMA); }
        p.add("spring.datasource.url", () -> URL + (URL.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA + ",public");
        p.add("spring.datasource.username", () -> USER); p.add("spring.datasource.password", () -> PASS);
    }
    @AfterAll static void cleanup() throws Exception {
        try (var c=DriverManager.getConnection(URL,USER,PASS); var s=c.createStatement()) { s.execute("drop schema " + SCHEMA + " cascade"); }
    }
    @TestConfiguration static class TimeConfig {
        @Bean @Primary Clock intervalClock() { return Clock.fixed(Instant.parse("2030-06-01T00:00:00Z"), ZoneOffset.UTC); }
    }
    @Autowired Accounts accounts;
    @Autowired ShopService shops;
    @Autowired ScheduleService schedules;
    @Autowired Bookings bookings;
    @Autowired JdbcClient db;
    @Autowired org.springframework.web.context.WebApplicationContext webContext;
    record Fixture(long shop, String slug, long service, long employee, long reader) {}
    Fixture fixture(int duration, Integer interval, List<ScheduleService.Shift> shifts) {
        String slug="interval-"+UUID.randomUUID();
        var owner=accounts.register(new Accounts.Register(slug,"Interval-test42","时间测试店铺",slug));
        var service=shops.saveOffering(owner.shopId(),null,new ShopService.OfferingInput("补习",duration,true,"FIXED",10000,interval));
        var employee=schedules.save(owner.shopId(),null,new ScheduleService.EmployeeInput("员工",true,List.of(service.id()),shifts,List.of()));
        shops.setPublished(owner.shopId(),true);
        long reader=db.sql("insert into reader_account(username,password_hash) values(?,'test') returning id").param("reader-"+UUID.randomUUID()).query(Long.class).single();
        return new Fixture(owner.shopId(),slug,service.id(),employee.id(),reader);
    }
    Fixture fixture(int duration, Integer interval) { return fixture(duration,interval,List.of(new ScheduleService.Shift(1,540,720))); }
    List<Bookings.Slot> slots(Fixture f) { return bookings.available(f.slug(),f.service(),f.employee(),DAY); }
    List<String> starts(Fixture f) { return slots(f).stream().map(s -> s.startsAt().toLocalTime().toString()).toList(); }
    Bookings.Create input(Fixture f, String time) { return new Bookings.Create(f.service(),f.employee(),OffsetDateTime.parse("2030-06-03T"+time+":00+08:00"),"同学","contact",UUID.randomUUID()); }

    @Test void defaultsToDurationAndRejectsStartsNotOnTheGrid() {
        var f=fixture(60,null);
        assertNull(shops.offerings(f.shop()).getFirst().startIntervalMinutes());
        assertEquals(List.of("09:00","10:00","11:00"),starts(f));
        assertThrows(ApiException.class,()->bookings.create(f.slug(),input(f,"09:15"),f.reader()));
        var booked=bookings.create(f.slug(),input(f,"10:00"),f.reader());
        assertEquals(60,Duration.between(booked.startsAt(),booked.endsAt()).toMinutes());
        assertEquals(List.of("09:00","11:00"),starts(f));
    }
    @Test void customIntervalChangesStartsButNeverShortensTheService() {
        var f=fixture(60,15);
        assertEquals(9,slots(f).size());
        assertTrue(starts(f).contains("09:15"));
        assertTrue(slots(f).stream().allMatch(s->Duration.between(s.startsAt(),s.endsAt()).toMinutes()==60));
        var booked=bookings.create(f.slug(),input(f,"09:15"),f.reader());
        assertTrue(slots(f).stream().noneMatch(s->s.startsAt().isBefore(booked.endsAt())&&s.endsAt().isAfter(booked.startsAt())));
        assertThrows(RuntimeException.class,()->bookings.create(f.slug(),input(f,"09:30"),f.reader()));
    }
    @Test void irregularDurationsRestartFromEachShiftAndFitInTheShift() {
        var shifts=List.of(new ScheduleService.Shift(1,547,720),new ScheduleService.Shift(1,790,900));
        for (int duration: List.of(40,50,75)) {
            var f=fixture(duration,null,shifts);
            assertTrue(starts(f).containsAll(List.of("09:07","13:10")));
            for (var slot: slots(f)) {
                int minute=slot.startsAt().getHour()*60+slot.startsAt().getMinute();
                assertTrue(shifts.stream().anyMatch(s->minute>=s.startMinute()&&(minute-s.startMinute())%duration==0&&minute+duration<=s.endMinute()));
                assertEquals(duration,Duration.between(slot.startsAt(),slot.endsAt()).toMinutes());
            }
            var first=slots(f).getFirst();
            var booked=bookings.create(f.slug(),new Bookings.Create(f.service(),f.employee(),first.startsAt(),"同学","contact",UUID.randomUUID()),f.reader());
            assertEquals(first.endsAt().toInstant(),booked.endsAt().toInstant());
        }
    }
    @Test void customIntervalIsIndependentAndMidnightIsAValidEnd() {
        var f=fixture(75,20,List.of(new ScheduleService.Shift(1,1305,1440)));
        assertEquals(List.of("21:45","22:05","22:25","22:45"),starts(f));
        var last=slots(f).getLast();
        assertEquals(DAY.plusDays(1),last.endsAt().toLocalDate());
        assertEquals(LocalTime.MIDNIGHT,last.endsAt().toLocalTime());
        assertEquals(last.endsAt().toInstant(),bookings.create(f.slug(),input(f,"22:45"),f.reader()).endsAt().toInstant());
    }
    @Test void settingsChangesPreserveExistingOrdersAndIdempotentRetries() {
        var f=fixture(60,15); var original=input(f,"09:15");
        var receipt=bookings.create(f.slug(),original,f.reader());
        shops.saveOffering(f.shop(),f.service(),new ShopService.OfferingInput("补习",75,true,"FIXED",12000,null));
        assertEquals(receipt,bookings.create(f.slug(),original,f.reader()));
        var history=bookings.mine(f.reader()).getFirst();
        assertEquals(receipt.startsAt(),history.startsAt()); assertEquals(receipt.endsAt(),history.endsAt());
        assertTrue(starts(f).stream().noneMatch(t->t.equals("09:15")));
        assertThrows(ApiException.class,()->bookings.create(f.slug(),input(f,"09:15"),f.reader()));
        assertEquals(List.of("10:15"),starts(f));
        shops.saveOffering(f.shop(),f.service(),new ShopService.OfferingInput("补习",40,true));
        assertNull(shops.offerings(f.shop()).getFirst().startIntervalMinutes());
        assertEquals(40,shops.offerings(f.shop()).getFirst().startStepMinutes());
    }
    @Test void intervalBoundsAreValidatedAndSaved() {
        var f=fixture(60,null);
        for(int interval:List.of(-1,0,481)) assertThrows(ApiException.class,()->shops.saveOffering(f.shop(),f.service(),new ShopService.OfferingInput("补习",60,true,"INQUIRE",null,interval)));
        for(int interval:List.of(1,15,30,60,480)) {
            var saved=shops.saveOffering(f.shop(),f.service(),new ShopService.OfferingInput("补习",60,true,"INQUIRE",null,interval));
            assertEquals(interval,saved.startIntervalMinutes());
            assertEquals(interval,shops.activeOffering(f.shop(),f.service()).startStepMinutes());
        }
        var shortShift=fixture(75,null,List.of(new ScheduleService.Shift(1,540,600)));
        assertTrue(slots(shortShift).isEmpty());
    }
    @Test void publicAndOwnerApisExposeTheIntervalAndRejectInvalidPayloads() throws Exception {
        var f=fixture(60,null);
        var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(webContext).build();
        var security=org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        security.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                new Accounts.Viewer(f.shop(),null,f.slug(),"OWNER"),null,List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_OWNER"))));
        org.springframework.security.core.context.SecurityContextHolder.setContext(security);
        try {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/public/"+f.slug()))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.services[0].durationMinutes").value(60));
            for(String interval: List.of("0","481","1.5","true","\"15\"")) {
                mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/owner/services/"+f.service())
                        .contentType("application/json").content("{\"name\":\"补习\",\"durationMinutes\":60,\"active\":true,\"priceMode\":\"INQUIRE\",\"priceCents\":null,\"startIntervalMinutes\":"+interval+"}"))
                        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
            }
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/owner/services/"+f.service())
                    .contentType("application/json").content("{\"name\":\"补习\",\"durationMinutes\":60,\"active\":true,\"priceMode\":\"INQUIRE\",\"priceCents\":null,\"startIntervalMinutes\":15}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.startIntervalMinutes").value(15));
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/public/"+f.slug()))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.services[0].startIntervalMinutes").value(15));
        } finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
    }

}
