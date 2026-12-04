package cn.shopbooking.library;

import cn.shopbooking.account.Accounts;
import cn.shopbooking.account.Readers;
import cn.shopbooking.shop.PlatformOperations;
import cn.shopbooking.web.ApiException;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(SeatReservationsTest.TimeConfig.class)
@EnabledIfEnvironmentVariable(named = "SEAT_TEST_DB_URL", matches = ".+")
class SeatReservationsTest {
    private static final String SCHEMA = "seat_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String URL = System.getenv("SEAT_TEST_DB_URL");
    private static final String USER = System.getenv().getOrDefault("SEAT_TEST_DB_USER", "shopbooking");
    private static final String PASSWORD = System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD", "");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) throws Exception {
        try (var connection = DriverManager.getConnection(URL, USER, PASSWORD);
             var statement = connection.createStatement()) {
            statement.execute("create schema " + SCHEMA);
        }
        properties.add("spring.datasource.url", () -> URL + (URL.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA + ",public");
        properties.add("spring.datasource.username", () -> USER);
        properties.add("spring.datasource.password", () -> PASSWORD);
    }

    @AfterAll
    static void cleanup() throws Exception {
        try (var connection = DriverManager.getConnection(URL, USER, PASSWORD);
             var statement = connection.createStatement()) {
            statement.execute("drop schema " + SCHEMA + " cascade");
        }
    }

    static class MutableClock extends Clock {
        private volatile Instant instant = Instant.parse("2030-06-01T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant, zone); }
        @Override public Instant instant() { return instant; }
        void at(String value) { instant = Instant.parse(value); }
    }

    @TestConfiguration
    static class TimeConfig {
        @Bean @Primary MutableClock testClock() { return new MutableClock(); }
    }

    @Autowired Readers readers;
    @Autowired Libraries libraries;
    @Autowired SeatReservations reservations;
    @Autowired SeatLifecycle lifecycle;
    @Autowired MutableClock clock;
    @Autowired cn.shopbooking.social.ReaderSocial social;
    @Autowired cn.shopbooking.shop.PlatformOperations platform;
    @Autowired cn.shopbooking.account.PlatformAdmins admins;
    @Autowired cn.shopbooking.account.AccountManagement accountManagement;
    @Autowired org.springframework.web.context.WebApplicationContext webContext;
    @Autowired org.springframework.security.web.FilterChainProxy springSecurityFilterChain;

    @Test
    void venueCoversValidateTheirResource() {
        var venue = platform.createVenue(new cn.shopbooking.shop.PlatformOperations.NewVenue("封面测试馆", "cover-fixture"));
        assertEquals("", platform.cover(venue.id()).cover());
        assertThrows(ApiException.class, () -> platform.saveCover(venue.id(), new cn.shopbooking.shop.PlatformOperations.Cover("bad")));
        assertThrows(ApiException.class, () -> platform.cover(-1));
    }

    @Test
    void savedLayoutCanChangeFacilitiesAndAislesWithoutLosingReservations() {
        clock.at("2030-06-01T00:00:00Z");
        var venue = platform.createVenue(new cn.shopbooking.shop.PlatformOperations.NewVenue("持续编辑测试", "editable-layout"));
        var seat = libraries.saveSeat(venue.id(), null, new Libraries.SeatInput("A01","东区",false,false,true,1,1,1));
        libraries.updateLayout(venue.id(), java.util.List.of(new Libraries.LayoutEdit(seat.id(),true,true,false,false,false,false)));
        assertTrue(libraries.seats(venue.id()).getFirst().nearWindow());
        assertEquals("LAYOUT_CHANGED", assertThrows(ApiException.class, () -> libraries.updateLayout(venue.id(),java.util.List.of(new Libraries.LayoutEdit(seat.id(),false,false,true,false,false,false)))).code());
        libraries.updateLayout(venue.id(), java.util.List.of(new Libraries.LayoutEdit(seat.id(),true,true,true,true,true,false)));
        assertTrue(libraries.seats(venue.id()).getFirst().aisle());
        assertFalse(libraries.seats(venue.id()).getFirst().active());
        libraries.updateLayout(venue.id(),java.util.List.of(new Libraries.LayoutEdit(seat.id(),true,true,false,true,true,true)));
        assertTrue(libraries.seats(venue.id()).getFirst().active());
        libraries.save(venue.id(),new Libraries.Settings(true,480,1200,60));
        var reader = readers.register(new Accounts.Credentials("layout-reader","reader-pass42"));
        var booking = reservations.create(reader.readerId(),venue.slug(),request(seat.id(),"2030-06-01T09:00:00+08:00"));
        assertEquals("SEAT_HAS_RESERVATIONS",assertThrows(ApiException.class, () -> libraries.updateLayout(venue.id(),java.util.List.of(new Libraries.LayoutEdit(seat.id(),true,true,true,true,true,false)))).code());
        assertFalse(libraries.seats(venue.id()).getFirst().aisle());
        assertEquals(booking.id(),reservations.mine(reader.readerId()).getFirst().id());
        libraries.addBatch(venue.id(),java.util.List.of(new Libraries.SeatInput("通道-2","通道",false,false,false,1,1,2,true)));
        assertTrue(libraries.seats(venue.id()).stream().anyMatch(Libraries.Seat::aisle));
    }

    @Test
    void batchPlacementIsAtomicAndReservesExistingPositions() throws Exception {
        var space = platform.createVenue(new cn.shopbooking.shop.PlatformOperations.NewVenue("布局测试", "batch-layout"));
        long id = space.id();
        libraries.saveSeat(id, null, new Libraries.SeatInput("旧座位", "东区", false, false, true, 2, null, null));
        var first = new Libraries.SeatInput("2F-01", "东区", true, true, true, 2, 2, 1);
        var autoCell = new Libraries.SeatInput("2F-02", "东区", false, false, true, 2, 1, 1);
        assertEquals("SEAT_LAYOUT_CONFLICT", assertThrows(ApiException.class,
                () -> libraries.addBatch(id, java.util.List.of(first, autoCell))).code());
        assertThrows(ApiException.class, () -> libraries.addBatch(id, java.util.List.of(first, first)));
        assertThrows(ApiException.class, () -> libraries.addBatch(id, java.util.List.of(first,
                new Libraries.SeatInput("越界", "东区", false, false, true, 2, 20, 13))));
        assertEquals(1, libraries.seats(id).size());

        var barrier = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var attempts = java.util.stream.Stream.of(first,
                    new Libraries.SeatInput("并发座号", "西区", true, true, true, 2, 2, 1))
                    .map(seat -> workers.submit(() -> {
                        barrier.await();
                        try { libraries.addBatch(id, java.util.List.of(seat)); return 1; }
                        catch (ApiException error) { assertEquals("SEAT_LAYOUT_CONFLICT", error.code()); return 0; }
                    })).toList();
            barrier.countDown();
            assertEquals(1, attempts.getFirst().get(10, TimeUnit.SECONDS) + attempts.getLast().get(10, TimeUnit.SECONDS));
        }
        var placed = libraries.seats(id).stream().filter(s -> s.mapRow() != null).findFirst().orElseThrow();
        assertTrue(placed.nearWindow() && placed.powerOutlet());
        assertEquals(3, libraries.addBatch(id, java.util.List.of(
                new Libraries.SeatInput("追加", "东区", false, true, true, 2, 2, 2))).size());
    }

    @Test
    void recycleBinPreservesHistoryAndBlocksNewWorkUntilReopened() {
        clock.at("2037-06-01T00:00:00Z");
        var venue = platform.createVenue(new cn.shopbooking.shop.PlatformOperations.NewVenue("回收测试", "trash-fixture"));
        long id = venue.id();
        var seat = libraries.saveSeat(id, null, new Libraries.SeatInput("A", "一区", true, false, true));
        var hours = new Libraries.Settings(true, 480, 1200, 60);
        libraries.save(id, hours);
        long reader = readers.register(new Accounts.Credentials("trash-reader", "test-pass42")).readerId();
        var booked = reservations.create(reader, venue.slug(), request(seat.id(), "2037-06-03T10:00:00+08:00"));
        assertEquals("VENUE_HAS_RESERVATIONS", assertThrows(ApiException.class, () -> platform.archiveVenue(id)).code());
        assertEquals(booked.id(), reservations.unfinished(id).getFirst().id());
        clock.at("2037-06-03T02:30:00Z");
        lifecycle.refresh();
        assertEquals("ACTIVE", reservations.unfinished(id).getFirst().status());
        assertThrows(ApiException.class, () -> platform.archiveVenue(id));
        clock.at("2037-06-03T03:01:00Z");
        lifecycle.refresh();
        platform.archiveVenue(id);
        assertTrue(platform.venues().stream().noneMatch(row -> row.id() == id));
        assertTrue(platform.venues(true).stream().anyMatch(row -> row.id() == id));
        assertTrue(platform.summary(lifecycle.now()).venueTasks().stream().noneMatch(row -> row.id() == id));
        assertThrows(ApiException.class, () -> libraries.venue(venue.slug()));
        assertThrows(ApiException.class, () -> libraries.save(id, hours));
        assertThrows(ApiException.class, () -> platform.requireVenue(id));
        assertEquals("COMPLETED", reservations.mine(reader).getFirst().status());
        platform.restoreVenue(id);
        assertFalse(libraries.settings(id).published());
        assertEquals(seat.id(), libraries.seats(id).getFirst().id());
        assertThrows(ApiException.class, () -> libraries.venue(venue.slug()));
        libraries.save(id, hours);
        assertEquals(id, libraries.venue(venue.slug()).shopId());
    }

    @Test
    void archiveCannotRaceAnUnfinishedBooking() throws Exception {
        clock.at("2038-06-01T00:00:00Z");
        var venue = platform.createVenue(new cn.shopbooking.shop.PlatformOperations.NewVenue("并发测试", "trash-race"));
        var seat = libraries.saveSeat(venue.id(), null, new Libraries.SeatInput("A", "一区", true, false, true));
        libraries.save(venue.id(), new Libraries.Settings(true, 480, 1200, 60));
        long reader = readers.register(new Accounts.Credentials("race-reader", "test-pass42")).readerId();
        var barrier = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var archive = workers.submit(() -> {
                barrier.await();
                try { platform.archiveVenue(venue.id()); return true; }
                catch (ApiException e) { assertEquals("VENUE_HAS_RESERVATIONS", e.code()); return false; }
            });
            var book = workers.submit(() -> {
                barrier.await();
                try { reservations.create(reader, venue.slug(), request(seat.id(), "2038-06-02T10:00:00+08:00")); return true; }
                catch (ApiException e) { assertEquals("NOT_FOUND", e.code()); return false; }
            });
            barrier.countDown();
            boolean archived = archive.get(10, TimeUnit.SECONDS);
            assertNotEquals(archived, book.get(10, TimeUnit.SECONDS));
            assertEquals(archived, reservations.unfinished(venue.id()).isEmpty());
        }
    }

    private SeatReservations.Create request(long seat, String start) {
        return new SeatReservations.Create(seat, java.time.OffsetDateTime.parse(start), UUID.randomUUID());
    }

    @Test
    void concurrencyPermissionsAndAutomaticReservationLifecycle() throws Exception {
        clock.at("2030-06-01T00:00:00Z");
        var owner = platform.createVenue(new PlatformOperations.NewVenue("测试自习室", "seat-test"));
        var other = platform.createVenue(new PlatformOperations.NewVenue("另一场所", "seat-other"));
        long first = readers.register(new Accounts.Credentials("reader-one", "test-pass42")).readerId();
        long second = readers.register(new Accounts.Credentials("reader-two", "test-pass42")).readerId();
        var config = new Libraries.Settings(false, 480, 1200, 60);
        libraries.save(owner.id(), config);
        var seatA = libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("A-01", "一楼", true, true, true, 1, 1, 1));
        var seatB = libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("A-02", "二楼", false, true, true, 2, 1, 1));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("DUP", "一楼", false, false, true, 1, 1, 1)));
        assertThrows(ApiException.class,
                () -> libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("INVALID", "一楼", false, false, true, 1, 1, null)));
        assertEquals(2, libraries.seats(owner.id()).get(1).floor());
        libraries.save(owner.id(), new Libraries.Settings(true, 480, 1200, 60));
        var start = "2030-06-01T09:00:00+08:00";
        var barrier = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var a = workers.submit(() -> { barrier.await(); return tryReserve(first, request(seatA.id(), start)); });
            var b = workers.submit(() -> { barrier.await(); return tryReserve(second, request(seatA.id(), start)); });
            barrier.countDown();
            assertEquals(1, a.get(10, TimeUnit.SECONDS) + b.get(10, TimeUnit.SECONDS));
        }
        var won = reservations.forOwner(owner.id(), LocalDate.parse("2030-06-01")).getFirst();
        long winner = reservations.mine(first).isEmpty() ? second : first;
        long loser = winner == first ? second : first;
        assertThrows(ApiException.class, () -> reservations.readerAction(loser, won.id(), "cancel"));
        assertThrows(ApiException.class, () -> reservations.ownerAction(other.id(), won.id(), "check-in"));
        assertThrows(ApiException.class, () -> libraries.saveSeat(other.id(), seatA.id(),
                new Libraries.SeatInput("X", "三楼", false, false, false)));
        assertEquals("ACTIVE_RESERVATION_EXISTS", assertThrows(ApiException.class,
                () -> reservations.create(winner, "seat-test", request(seatB.id(), start))).code());
        assertEquals("INVALID_RESERVATION_STATE", assertThrows(ApiException.class,
                () -> reservations.ownerAction(owner.id(), won.id(), "check-in")).code());
        reservations.readerAction(winner, won.id(), "cancel");
        var sameReaderBarrier = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var a = workers.submit(() -> {
                sameReaderBarrier.await();
                return tryReserve(first, request(seatA.id(), start), "ACTIVE_RESERVATION_EXISTS");
            });
            var b = workers.submit(() -> {
                sameReaderBarrier.await();
                return tryReserve(first, request(seatB.id(), start), "ACTIVE_RESERVATION_EXISTS");
            });
            sameReaderBarrier.countDown();
            assertEquals(1, a.get(10, TimeUnit.SECONDS) + b.get(10, TimeUnit.SECONDS));
        }
        var active = reservations.mine(first).stream().filter(row -> row.status().equals("RESERVED")).findFirst().orElseThrow();
        reservations.readerAction(first, active.id(), "cancel");
        var retry = request(seatA.id(), start);
        var booked = reservations.create(first, "seat-test", retry);
        assertEquals(booked.id(), reservations.create(first, "seat-test", retry).id());
        assertEquals("REQUEST_KEY_REUSED", assertThrows(ApiException.class, () -> reservations.create(first, "seat-test",
                new SeatReservations.Create(seatB.id(), retry.startsAt(), retry.requestKey()))).code());
        reservations.create(second, "seat-test", request(seatB.id(), start));
        // Real PostgreSQL constraints remain active during simultaneous requests.
        clock.at("2030-06-01T01:15:00Z");
        lifecycle.refresh();
        assertEquals("ACTIVE", reservations.mine(first).getFirst().status());
        assertEquals("ACTIVE_RESERVATION_EXISTS", assertThrows(ApiException.class,
                () -> reservations.create(first, "seat-test", request(seatA.id(), "2030-06-01T10:00:00+08:00"))).code());
        clock.at("2030-06-01T02:00:00Z");
        lifecycle.refresh();
        assertEquals("COMPLETED", reservations.mine(first).getFirst().status());
        // Repeated reservations expire normally without a check-in action or suspension.
        for (int hour = 11; hour <= 15; hour += 2) {
            reservations.create(first, "seat-test", request(seatA.id(), "2030-06-01T" + hour + ":00:00+08:00"));
            clock.at("2030-06-01T" + String.format("%02d", hour - 8) + ":00:00Z");
            lifecycle.refresh();
            assertEquals("ACTIVE", reservations.mine(first).getFirst().status());
            clock.at("2030-06-01T" + String.format("%02d", hour - 7) + ":00:00Z");
            lifecycle.refresh();
            assertEquals("COMPLETED", reservations.mine(first).getFirst().status());
        }
        clock.at("2030-06-09T00:00:00Z");
        var checkin = reservations.create(first, "seat-test", request(seatA.id(), "2030-06-09T09:00:00+08:00"));
        clock.at("2030-06-09T01:00:00Z");
        lifecycle.refresh();
        assertEquals("ACTIVE", reservations.mine(first).getFirst().status());
        clock.at("2030-06-09T02:00:00Z");
        lifecycle.refresh();
        assertEquals("COMPLETED", reservations.mine(first).getFirst().status());
        var finish = reservations.create(first, "seat-test", request(seatA.id(), "2030-06-09T11:00:00+08:00"));
        clock.at("2030-06-09T03:00:00Z");
        lifecycle.refresh();
        assertEquals("COMPLETED", reservations.readerAction(first, finish.id(), "finish").status());
        assertEquals("COMPLETED", reservations.readerAction(first, finish.id(), "finish").status());
    }

    @Test
    void remindersConsentPrivacyAndSeatChanges() {
        clock.at("2031-06-01T00:00:00Z");
        var owner = platform.createVenue(new PlatformOperations.NewVenue("交流测试馆", "social-test"));
        long a = readers.register(new Accounts.Credentials("social-a", "test-pass42")).readerId();
        long b = readers.register(new Accounts.Credentials("social-b", "test-pass42")).readerId();
        long c = readers.register(new Accounts.Credentials("social-c", "test-pass42")).readerId();
        libraries.save(owner.id(), new Libraries.Settings(false, 480, 1200, 60));
        var seatA = libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("S1", "阅读区", false, true, true));
        var seatB = libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("S2", "阅读区", false, true, true));
        var seatC = libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("S3", "阅读区", false, true, true));
        libraries.save(owner.id(), new Libraries.Settings(true, 480, 1200, 60));
        var bookingA = reservations.create(a, "social-test", request(seatA.id(), "2031-06-01T09:00:00+08:00"));
        var bookingB = reservations.create(b, "social-test", request(seatB.id(), "2031-06-01T09:00:00+08:00"));
        var bookingC = reservations.create(c, "social-test", request(seatC.id(), "2031-06-01T09:00:00+08:00"));
        var target = new cn.shopbooking.social.ReaderSocial.Target(seatB.id(), "VOICE", bookingB.id());
        assertEquals("RESERVATION_NOT_STARTED", assertThrows(ApiException.class, () -> social.remind(a, "social-test", target)).code());
        clock.at("2031-06-01T01:00:00Z");
        lifecycle.refresh();
        var visible = social.present(a, "social-test");
        assertFalse(visible.stream().filter(seat -> seat.id() == seatA.id()).findFirst().orElseThrow().available());
        var contact = visible.stream().filter(seat -> seat.id() == seatB.id()).findFirst().orElseThrow();
        assertEquals("同馆读者", contact.nickname());
        assertTrue(contact.chatEnabled());
        assertEquals(bookingB.id(), contact.reservationId());
        assertEquals("READER_CHANGED", assertThrows(ApiException.class, () -> social.remind(a, "social-test",
                new cn.shopbooking.social.ReaderSocial.Target(seatB.id(), "VOICE", UUID.randomUUID()))).code());
        social.remind(a, "social-test", target);
        social.remind(c, "social-test", target);
        assertEquals(1, social.notices(b).size());
        assertTrue(social.notices(a).isEmpty());
        var reminder = social.notices(b).getFirst();
        assertThrows(ApiException.class, () -> social.acknowledge(c, reminder.id()));
        social.acknowledge(b, reminder.id());
        assertTrue(social.notices(b).getFirst().acknowledged());
        social.preferences(b, new cn.shopbooking.social.ReaderSocial.Preferences("安静读者", false));
        var unavailable = social.present(a, "social-test").stream().filter(seat -> seat.id() == seatB.id()).findFirst().orElseThrow();
        assertEquals("安静读者", unavailable.nickname());
        assertFalse(unavailable.chatEnabled());
        assertEquals("CHAT_DISABLED", assertThrows(ApiException.class, () -> social.invite(a, "social-test", target)).code());
        social.preferences(b, new cn.shopbooking.social.ReaderSocial.Preferences("安静读者", true));
        var chat = social.invite(a, "social-test", target);
        assertEquals("同馆读者", chat.nickname());
        assertEquals(chat.id(), social.invite(a, "social-test", target).id());
        var text = new cn.shopbooking.social.ReaderSocial.Send("你好，一起学习吗？", UUID.randomUUID());
        assertThrows(ApiException.class, () -> social.send(a, chat.id(), text));
        assertThrows(ApiException.class, () -> social.action(a, chat.id(), "accept"));
        assertThrows(ApiException.class, () -> social.messages(c, chat.id()));
        social.action(b, chat.id(), "accept");
        var sent = social.send(a, chat.id(), text);
        assertEquals(sent.id(), social.send(a, chat.id(), text).id());
        assertEquals("安静读者", social.chats(a).getFirst().nickname());
        assertEquals(1, social.chats(b).getFirst().unread());
        social.seen(b, chat.id(), 0);
        assertEquals(1, social.chats(b).getFirst().unread());
        social.seen(b, chat.id(), sent.id());
        assertEquals(0, social.chats(b).getFirst().unread());
        // A later occupant of B's seat has no access to A and B's accepted chat.
        reservations.readerAction(b, bookingB.id(), "finish");
        assertThrows(ApiException.class, () -> social.remind(a, "social-test", target));
        social.send(a, chat.id(), new cn.shopbooking.social.ReaderSocial.Send("之后再交流", UUID.randomUUID()));
        assertEquals(2, social.messages(b, chat.id()).size());
        assertTrue(social.chats(c).isEmpty());
        var declined = social.invite(a, "social-test",
                new cn.shopbooking.social.ReaderSocial.Target(seatC.id(), null, bookingC.id()));
        social.action(c, declined.id(), "decline");
        var declinedState = social.chats(a).stream().filter(row -> row.id().equals(declined.id())).findFirst().orElseThrow();
        assertEquals("DECLINED", declinedState.status());
        assertEquals("RECIPIENT_DECLINED", declinedState.resolutionReason());
        social.action(a, declined.id(), "close");
        assertEquals("同馆读者", social.chats(a).stream().filter(row -> row.id().equals(declined.id()))
                .findFirst().orElseThrow().nickname());
        assertThrows(ApiException.class, () -> social.invite(a, "social-test",
                new cn.shopbooking.social.ReaderSocial.Target(seatC.id(), null, bookingC.id())));
        social.action(b, chat.id(), "block");
        var hidden = social.present(a, "social-test").stream().filter(seat -> seat.id() == seatB.id()).findFirst().orElseThrow();
        assertFalse(hidden.available());
        assertFalse(hidden.chatEnabled());
        assertNull(hidden.nickname());
        assertNull(hidden.reservationId());
        assertThrows(ApiException.class, () -> social.send(a, chat.id(),
                new cn.shopbooking.social.ReaderSocial.Send("被屏蔽后不能发送", UUID.randomUUID())));
    }

    @Test
    void futureReservationsCanChatAndBindToTheSelectedReaderOnASharedSeat() {
        clock.at("2032-06-01T00:00:00Z");
        var owner = platform.createVenue(new PlatformOperations.NewVenue("提前交流测试馆", "future-social"));
        long a = readers.register(new Accounts.Credentials("future-a", "test-pass42")).readerId();
        long b = readers.register(new Accounts.Credentials("future-b", "test-pass42")).readerId();
        long c = readers.register(new Accounts.Credentials("future-c", "test-pass42")).readerId();
        long outsider = readers.register(new Accounts.Credentials("future-outsider", "test-pass42")).readerId();
        libraries.save(owner.id(), new Libraries.Settings(false, 480, 1200, 60));
        var ownSeat = libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("F1", "阅读区", false, true, true));
        var sharedSeat = libraries.saveSeat(owner.id(), null, new Libraries.SeatInput("F2", "阅读区", false, true, true));
        libraries.save(owner.id(), new Libraries.Settings(true, 480, 1200, 60));
        libraries.save(owner.id(), new Libraries.Settings(true, 540, 1200, 180));
        reservations.create(a, "future-social", request(ownSeat.id(), "2032-06-02T09:00:00+08:00"));
        libraries.save(owner.id(), new Libraries.Settings(true, 480, 1200, 60));
        var bookingB = reservations.create(b, "future-social", request(sharedSeat.id(), "2032-06-02T09:00:00+08:00"));
        var bookingC = reservations.create(c, "future-social", request(sharedSeat.id(), "2032-06-02T10:00:00+08:00"));
        assertEquals("RESERVATION_REQUIRED", assertThrows(ApiException.class, () -> social.present(outsider, "future-social")).code());
        var targets = social.present(a, "future-social").stream().filter(seat -> seat.id() == sharedSeat.id()).toList();
        assertEquals(2, targets.size());
        assertTrue(targets.stream().allMatch(ReaderSocialSeat -> ReaderSocialSeat.available() && ReaderSocialSeat.chatEnabled() && !ReaderSocialSeat.remindersEnabled()));
        assertEquals(2, targets.stream().map(cn.shopbooking.social.ReaderSocial.PresentSeat::startsAt).distinct().count());
        var targetB = new cn.shopbooking.social.ReaderSocial.Target(sharedSeat.id(), "VOICE", bookingB.id());
        var targetC = new cn.shopbooking.social.ReaderSocial.Target(sharedSeat.id(), "VOICE", bookingC.id());
        assertEquals("RESERVATION_NOT_STARTED", assertThrows(ApiException.class, () -> social.remind(a, "future-social", targetC)).code());
        social.preferences(b, new cn.shopbooking.social.ReaderSocial.Preferences("稍后聊", false));
        assertEquals("CHAT_DISABLED", assertThrows(ApiException.class, () -> social.invite(a, "future-social", targetB)).code());
        var chatC = social.invite(a, "future-social", targetC);
        assertEquals("future-social", chatC.venueSlug());
        assertEquals("提前交流测试馆", chatC.venueName());
        assertEquals(chatC.id(), social.invite(a, "future-social", targetC).id());
        var pendingTarget = social.present(a, "future-social").stream().filter(row -> bookingC.id().equals(row.reservationId())).findFirst().orElseThrow();
        assertEquals(chatC.id(), pendingTarget.chatId());
        assertEquals("PENDING", pendingTarget.chatStatus());
        assertEquals("PENDING", social.chats(a).getFirst().status());
        assertTrue(social.chats(b).isEmpty());
        assertEquals(chatC.id(), social.chats(c).getFirst().id());
        var message = new cn.shopbooking.social.ReaderSocial.Send("明天一起学习吗？", UUID.randomUUID());
        assertThrows(ApiException.class, () -> social.send(a, chatC.id(), message));
        social.action(c, chatC.id(), "accept");
        assertEquals("ACCEPTED", social.present(a, "future-social").stream().filter(row -> bookingC.id().equals(row.reservationId())).findFirst().orElseThrow().chatStatus());
        social.send(a, chatC.id(), message);
        assertEquals(1, social.messages(c, chatC.id()).size());
        assertThrows(ApiException.class, () -> social.messages(b, chatC.id()));
        social.preferences(b, new cn.shopbooking.social.ReaderSocial.Preferences("稍后聊", true));
        var chatB = social.invite(a, "future-social", targetB);
        reservations.readerAction(b, bookingB.id(), "cancel");
        assertEquals("PENDING", social.chats(a).stream().filter(chat -> chat.id().equals(chatB.id())).findFirst().orElseThrow().status());
        social.action(b, chatB.id(), "accept");
        assertEquals("ACCEPTED", social.chats(a).stream().filter(chat -> chat.id().equals(chatB.id())).findFirst().orElseThrow().status());
        assertEquals("READER_CHANGED", assertThrows(ApiException.class, () -> social.invite(a, "future-social", targetB)).code());
        var otherVenue = platform.createVenue(new cn.shopbooking.shop.PlatformOperations.NewVenue("其他图书馆", "future-other"));
        libraries.saveSeat(otherVenue.id(), null, new Libraries.SeatInput("X1", "阅读区", false, true, true));
        libraries.save(otherVenue.id(), new Libraries.Settings(true, 480, 1200, 60));
        assertEquals("RESERVATION_REQUIRED", assertThrows(ApiException.class, () -> social.present(a, "future-other")).code());
        assertEquals("RESERVATION_REQUIRED", assertThrows(ApiException.class, () -> social.invite(a, "future-other", targetC)).code());
        admins.provision("social-account-admin", "test-pass42");
        var manager = admins.login(new Accounts.Credentials("social-account-admin", "test-pass42"));
        accountManagement.status(manager, "READER", "future-c", false);
        assertTrue(social.present(a, "future-social").stream().noneMatch(row -> bookingC.id().equals(row.reservationId())));
        assertEquals("CONTACT_UNAVAILABLE", assertThrows(ApiException.class, () -> social.send(a, chatC.id(),
                new cn.shopbooking.social.ReaderSocial.Send("停用后不能继续联系", UUID.randomUUID()))).code());
        assertEquals(1, social.messages(a, chatC.id()).size());
    }


    @Test
    void expiredReservationDoesNotBlockNextBookingWhenSchedulerHasNotRun() {
        clock.at("2040-06-01T00:00:00Z");
        var venue=platform.createVenue(new PlatformOperations.NewVenue("到期兜底测试","expiry-"+UUID.randomUUID()));
        var seat=libraries.saveSeat(venue.id(),null,new Libraries.SeatInput("A1","一区",false,true,true));
        libraries.save(venue.id(),new Libraries.Settings(true,480,1320,60));
        long reader=readers.register(new Accounts.Credentials("expiry-"+UUID.randomUUID(),"test-pass42")).readerId();
        var first=reservations.create(reader,venue.slug(),request(seat.id(),"2040-06-01T09:00:00+08:00"));
        // No lifecycle.refresh call: create must expire the row inside its own transaction.
        clock.at("2040-06-01T02:00:00Z");
        var next=reservations.create(reader,venue.slug(),request(seat.id(),"2040-06-01T11:00:00+08:00"));
        assertEquals("COMPLETED",reservations.mine(reader).stream().filter(r->r.id().equals(first.id())).findFirst().orElseThrow().status());
        assertEquals("RESERVED",next.status());
        var conflict=assertThrows(ApiException.class,()->reservations.create(reader,venue.slug(),request(seat.id(),"2040-06-02T10:00:00+08:00")));
        assertEquals("ACTIVE_RESERVATION_EXISTS",conflict.code());assertTrue(conflict.getMessage().contains("2040-06-01 11:00"));assertTrue(conflict.getMessage().contains("北京时间"));
        clock.at("2040-06-01T04:00:00Z");
        assertEquals("COMPLETED",reservations.readerAction(reader,next.id(),"finish").status());
        assertEquals("COMPLETED",reservations.readerAction(reader,next.id(),"finish").status());
    }
    private int tryReserve(long reader, SeatReservations.Create input) {
        return tryReserve(reader, input, "SLOT_UNAVAILABLE");
    }

    private int tryReserve(long reader, SeatReservations.Create input, String code) {
        try {
            reservations.create(reader, "seat-test", input);
            return 1;
        } catch (ApiException conflict) {
            assertEquals(code, conflict.code());
            return 0;
        }
    }
}
