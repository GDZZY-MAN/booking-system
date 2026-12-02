package cn.shopbooking.account;

import cn.shopbooking.web.ApiException;
import java.sql.DriverManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "SEAT_TEST_DB_URL", matches = ".+")
class AccountManagementTest {
    private static final String SCHEMA = "accounts_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String URL = System.getenv("SEAT_TEST_DB_URL");
    private static final String USER = System.getenv().getOrDefault("SEAT_TEST_DB_USER", "shopbooking");
    private static final String PASSWORD = System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD", "");
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) throws Exception {
        try (var connection = DriverManager.getConnection(URL, USER, PASSWORD); var statement = connection.createStatement()) {
            statement.execute("create schema " + SCHEMA);
        }
        properties.add("spring.datasource.url", () -> URL + (URL.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA + ",public");
        properties.add("spring.datasource.username", () -> USER);
        properties.add("spring.datasource.password", () -> PASSWORD);
    }
    @AfterAll static void cleanup() throws Exception {
        try (var connection = DriverManager.getConnection(URL, USER, PASSWORD); var statement = connection.createStatement()) {
            statement.execute("drop schema " + SCHEMA + " cascade");
        }
    }
    @Autowired Accounts accounts;
    @Autowired Readers readers;
    @Autowired PlatformAdmins admins;
    @Autowired AccountManagement management;
    @Autowired JdbcClient db;
    @Autowired WebApplicationContext webContext;
    @Autowired FilterChainProxy security;
    @Autowired cn.shopbooking.shop.ShopService shops;
    @Test void accountFirstRegistrationKeepsResumablePrivateDraft() {
        var owner = accounts.register(new Accounts.Register("draft-owner", "draft-pass42", null, null, null, null));
        assertFalse(shops.get(owner.shopId()).setupComplete());
        assertFalse(shops.get(owner.shopId()).published());
        assertEquals(owner.shopId(), accounts.login(new Accounts.Credentials("draft-owner", "draft-pass42")).shopId());
        shops.update(owner.shopId(), new cn.shopbooking.shop.ShopService.Details("完成店铺", "介绍", "completed-draft"));
        assertTrue(shops.get(owner.shopId()).setupComplete());
        assertEquals("completed-draft", shops.get(owner.shopId()).slug());
    }
    @Test void deletionRequiresExactConfirmationProtectsRelationsAndInvalidatesSessions() {
        var actor = admin("delete-admin");
        var reader = readers.register(new Accounts.Credentials("delete-reader", "reader-pass42"));
        assertThrows(ApiException.class, () -> management.delete(actor, "READER", "delete-reader", "wrong"));
        management.delete(actor, "READER", "delete-reader", "delete-reader");
        assertFalse(management.valid(reader));
        assertEquals(1L, db.sql("select count(*) from account_management_event where target_username='delete-reader' and action='DELETE'").query(Long.class).single());
        var linked = readers.register(new Accounts.Credentials("linked-reader", "reader-pass42"));
        db.sql("insert into reader_social_preferences(reader_id, nickname) values (?, '保留记录')").param(linked.readerId()).update();
        assertEquals("ACCOUNT_HAS_RECORDS", assertThrows(ApiException.class, () -> management.delete(actor,"READER","linked-reader","linked-reader")).code());
        assertTrue(management.valid(linked));
        assertThrows(ApiException.class, () -> management.delete(actor,"ADMIN",actor.username(),actor.username()));
        var owner = accounts.register(new Accounts.Register("linked-owner","owner-pass42","保留店铺","linked-owner"));
        assertEquals("ACCOUNT_HAS_SHOP", assertThrows(ApiException.class, () -> management.delete(actor,"OWNER",owner.username(),owner.username())).code());
    }
    private Accounts.Viewer admin(String name) {
        admins.provision(name, "admin-test-pass42");
        return admins.login(new Accounts.Credentials(name, "admin-test-pass42"));
    }
    private MockMvc mvc() { return MockMvcBuilders.webAppContextSetup(webContext).addFilters(security).build(); }
    private MockHttpSession session(Accounts.Viewer viewer) {
        var session = new MockHttpSession();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(viewer, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + viewer.role()))));
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }
    private String csrf(MockMvc mvc, MockHttpSession session) throws Exception {
        var result = mvc.perform(get("/api/v1/auth/csrf").session(session)).andReturn();
        return ((CsrfToken) result.getRequest().getAttribute(CsrfToken.class.getName())).getToken();
    }
    @Test void roleNamespacesPaginationAndAdminOnlyWrites() throws Exception {
        var admin = admin("list-admin");
        var reader = readers.register(new Accounts.Credentials("shared-name", "reader-test-pass42"));
        var owner = accounts.register(new Accounts.Register("shared-name", "owner-test-pass42", "同名商家", "account-shared"));
        var rows = management.list("SHARED-NAME", "", null, 1);
        assertEquals(2, rows.total());
        assertEquals(List.of("OWNER", "READER"), rows.items().stream().map(AccountManagement.Row::role).toList());
        management.status(admin, "READER", "shared-name", false);
        assertTrue(management.valid(owner));
        assertFalse(management.valid(reader));
        assertEquals(1, management.list("shared-name", "READER", false, 1).total());
        assertThrows(ApiException.class, () -> management.status(admin, "HACK", "shared-name", true));
        assertThrows(ApiException.class, () -> management.list("", "", null, 0));
        for (int i = 0; i < 21; i++) readers.register(new Accounts.Credentials("paged-reader-" + i, "reader-test-pass42"));
        assertEquals(20, management.list("paged-reader-", "READER", null, 1).items().size());
        assertEquals(1, management.list("paged-reader-", "READER", null, 2).items().size());
        var mvc = mvc();
        assertEquals(401, mvc.perform(get("/api/v1/admin/accounts")).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(get("/api/v1/admin/accounts").session(session(owner))).andReturn().getResponse().getStatus());
        var s = session(admin);
        var response = mvc.perform(get("/api/v1/admin/accounts?q=shared-name").session(s)).andReturn().getResponse();
        assertEquals(200, response.getStatus());
        assertFalse(response.getContentAsString().contains("password"));
        assertEquals(403, mvc.perform(put("/api/v1/admin/accounts/READER/shared-name/status").session(s)
                .contentType("application/json").content("{\"enabled\":true}")).andReturn().getResponse().getStatus());
        var ownerSession = session(owner);
        assertEquals(403, mvc.perform(put("/api/v1/admin/accounts/READER/shared-name/status").session(ownerSession)
                .header("X-CSRF-TOKEN", csrf(mvc, ownerSession)).contentType("application/json").content("{\"enabled\":true}"))
                .andReturn().getResponse().getStatus());
        assertEquals(204, mvc.perform(put("/api/v1/admin/accounts/READER/shared-name/status").session(s)
                .header("X-CSRF-TOKEN", csrf(mvc, s)).contentType("application/json").content("{\"enabled\":true}"))
                .andReturn().getResponse().getStatus());
    }
    @Test void disabledAndResetAccountsLoseExistingSessions() throws Exception {
        var admin = admin("reset-admin");
        var viewer = readers.register(new Accounts.Credentials("session-reader", "old-reader-pass42"));
        var mvc = mvc(); var first = session(viewer); var second = session(viewer);
        management.status(admin, "READER", viewer.username(), false);
        assertEquals("ACCOUNT_DISABLED", assertThrows(ApiException.class, () -> readers.login(new Accounts.Credentials(viewer.username(), "old-reader-pass42"))).code());
        assertEquals(401, mvc.perform(get("/api/v1/reader/reservations").session(first)).andReturn().getResponse().getStatus());
        management.status(admin, "READER", viewer.username(), true);
        // Restoring an account must not revive another session that predates the disable.
        assertEquals(401, mvc.perform(get("/api/v1/auth/me").session(second)).andReturn().getResponse().getStatus());
        var fresh = readers.login(new Accounts.Credentials(viewer.username(), "old-reader-pass42"));
        var third = session(fresh);
        assertEquals(200, mvc.perform(get("/api/v1/auth/me").session(third)).andReturn().getResponse().getStatus());
        management.resetPassword(admin, "READER", viewer.username(), "new-reader-pass42");
        assertEquals(401, mvc.perform(get("/api/v1/reader/social/chats").session(third)).andReturn().getResponse().getStatus());
        assertThrows(ApiException.class, () -> readers.login(new Accounts.Credentials(viewer.username(), "old-reader-pass42")));
        assertTrue(management.valid(readers.login(new Accounts.Credentials(viewer.username(), "new-reader-pass42"))));
        assertEquals(List.of("DISABLE", "ENABLE", "RESET_PASSWORD"), db.sql("select action from account_management_event where target_username = ? order by id")
                .param(viewer.username()).query(String.class).list());
        var serialized = mvc.perform(get("/api/v1/auth/me").session(session(admin))).andReturn().getResponse().getContentAsString();
        assertFalse(serialized.contains("authVersion"));
    }
    @Test void ownPasswordRequiresOldPasswordAndInvalidatesOtherLogins() throws Exception {
        var admin = admin("own-admin");
        assertThrows(ApiException.class, () -> management.status(admin, "ADMIN", admin.username(), false));
        assertThrows(ApiException.class, () -> management.resetPassword(admin, "ADMIN", admin.username(), "other-test-pass42"));
        assertThrows(ApiException.class, () -> management.changeOwnPassword(admin, "incorrect-pass42", "changed-test-pass42"));
        assertTrue(management.valid(admin));
        var mvc = mvc(); var first = session(admin); var second = session(admin);
        assertEquals(204, mvc.perform(post("/api/v1/admin/password").session(first).header("X-CSRF-TOKEN", csrf(mvc, first))
                .contentType("application/json").content("{\"oldPassword\":\"admin-test-pass42\",\"newPassword\":\"changed-test-pass42\"}"))
                .andReturn().getResponse().getStatus());
        assertTrue(first.isInvalid());
        assertEquals(401, mvc.perform(get("/api/v1/admin/accounts").session(second)).andReturn().getResponse().getStatus());
        admins.provision(admin.username(), "admin-test-pass42");
        assertThrows(ApiException.class, () -> admins.login(new Accounts.Credentials(admin.username(), "admin-test-pass42")));
        assertTrue(management.valid(admins.login(new Accounts.Credentials(admin.username(), "changed-test-pass42"))));
    }
    @Test void merchantAndEmployeeCredentialsAlsoExpireTheirSessions() throws Exception {
        var admin = admin("staff-admin");
        var owner = accounts.register(new Accounts.Register("credential-owner", "owner-test-pass42", "账号测试商家", "credentials-shop"));
        long employee = db.sql("insert into employee(shop_id, name) values (?, '测试员工') returning id").param(owner.shopId()).query(Long.class).single();
        var invitation = accounts.invite(owner.shopId(), employee);
        var staff = accounts.accept(new Accounts.Accept(invitation.token(), "credential-staff", "staff-test-pass42"));
        var mvc = mvc(); var oldOwner = session(owner); var oldStaff = session(staff);
        management.status(admin, "EMPLOYEE", staff.username(), false);
        assertEquals(401, mvc.perform(get("/api/v1/employee/bookings").session(oldStaff)).andReturn().getResponse().getStatus());
        assertEquals("ACCOUNT_DISABLED", assertThrows(ApiException.class, () -> accounts.login(new Accounts.Credentials(staff.username(), "staff-test-pass42"))).code());
        management.status(admin, "EMPLOYEE", staff.username(), true);
        assertTrue(management.valid(accounts.login(new Accounts.Credentials(staff.username(), "staff-test-pass42"))));
        management.resetPassword(admin, "OWNER", owner.username(), "new-owner-test42");
        assertEquals(401, mvc.perform(get("/api/v1/owner/services").session(oldOwner)).andReturn().getResponse().getStatus());
        assertThrows(ApiException.class, () -> accounts.login(new Accounts.Credentials(owner.username(), "owner-test-pass42")));
        assertTrue(management.valid(accounts.login(new Accounts.Credentials(owner.username(), "new-owner-test42"))));
    }
    @Test void atLeastOneAdminSurvivesAccountStatusChanges() {
        var first = admin("guard-first"); var second = admin("guard-second");
        management.status(first, "ADMIN", second.username(), false);
        assertFalse(management.valid(second));
        assertEquals("ACCOUNT_DISABLED", assertThrows(ApiException.class, () -> admins.login(new Accounts.Credentials(second.username(), "admin-test-pass42"))).code());
        // Make this the only enabled admin in this isolated test schema.
        var others = db.sql("select username from platform_admin where enabled and username <> ?").param(first.username()).query(String.class).list();
        db.sql("update platform_admin set enabled = false where username <> ?").param(first.username()).update();
        try {
            assertEquals("LAST_ADMIN", assertThrows(ApiException.class, () -> management.status(second, "ADMIN", first.username(), false)).code());
            assertTrue(management.valid(first));
        } finally {
            for (String name : others) db.sql("update platform_admin set enabled = true where username = ?").param(name).update();
        }
    }
}
