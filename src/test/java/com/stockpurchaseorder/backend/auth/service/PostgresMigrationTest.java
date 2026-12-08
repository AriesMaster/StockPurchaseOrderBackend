package com.stockpurchaseorder.backend.auth.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class PostgresMigrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine")
            .withDatabaseName("stockflow_test")
            .withInitScript("postgres-test-init.sql");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.url", postgres::getJdbcUrl);
        registry.add("spring.flyway.user", postgres::getUsername);
        registry.add("spring.flyway.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void migrationsCreateAuthenticationSchema() {
        assertEquals("stockflow_test", jdbc.queryForObject("select current_database()", String.class));
        assertEquals(2, jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success and version in ('1','2')", Integer.class));
        assertEquals(4, jdbc.queryForObject(
                "select count(*) from pg_tables where schemaname = 'public' and rowsecurity and tablename in ('app_user','auth_session','refresh_token','account_token')", Integer.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
                "select has_table_privilege('anon', 'public.app_user', 'SELECT')", Boolean.class));
    }

    @Autowired SessionService sessions;
    @Autowired RefreshTokenService tokens;
    @Autowired AccessTokenService access;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder passwords;

    private long user(boolean enabled) {
        return jdbc.queryForObject(
                "insert into app_user(email,password_hash,role,enabled) values (?,?, 'ADMIN',?) returning id",
                Long.class, java.util.UUID.randomUUID() + "@example.test", passwords.encode("test-only-password"), enabled);
    }

    private boolean revoked(java.util.UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select revoked_at is not null from auth_session where id=?", Boolean.class, id));
    }

    @Test
    void createsSessionAndStoresOnlyRefreshDigest() {
        long id = user(true);
        var credentials = sessions.create(id).orElseThrow();
        assertEquals(Long.toString(id), access.decode(credentials.accessToken()).getSubject());
        assertEquals(id, jdbc.queryForObject("select user_id from auth_session where id=?", Long.class, credentials.sessionId()));
        assertEquals(tokens.digest(credentials.refreshToken()), jdbc.queryForObject(
                "select token_digest from refresh_token where session_id=?", String.class, credentials.sessionId()));
        assertFalse(revoked(credentials.sessionId()));
    }

    @Test
    void rotatesTokenAndConsumesPreviousToken() {
        var first = sessions.create(user(true)).orElseThrow();
        var second = sessions.rotate(first.refreshToken()).orElseThrow();
        assertEquals(first.sessionId(), second.sessionId());
        assertNotEquals(first.refreshToken(), second.refreshToken());
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "select consumed_at is not null from refresh_token where token_digest=?",
                Boolean.class, tokens.digest(first.refreshToken())));
        assertEquals(2, jdbc.queryForObject("select count(*) from refresh_token where session_id=?", Integer.class, first.sessionId()));
    }

    @Test
    void reusedTokenRevokesEntireSession() {
        var first = sessions.create(user(true)).orElseThrow();
        var second = sessions.rotate(first.refreshToken()).orElseThrow();
        assertTrue(sessions.rotate(first.refreshToken()).isEmpty());
        assertTrue(revoked(first.sessionId()));
        assertTrue(sessions.rotate(second.refreshToken()).isEmpty());
    }

    @Test
    void onlyOwnerCanRevokeSession() {
        long owner = user(true);
        var first = sessions.create(owner).orElseThrow();
        sessions.revoke(first.sessionId(), user(true));
        assertFalse(revoked(first.sessionId()));
        sessions.revoke(first.sessionId(), owner);
        assertTrue(revoked(first.sessionId()));
        assertTrue(sessions.rotate(first.refreshToken()).isEmpty());
    }

    @Test
    void disabledUsersCannotCreateOrRefreshSessions() {
        assertTrue(sessions.create(user(false)).isEmpty());
        long id = user(true);
        var first = sessions.create(id).orElseThrow();
        jdbc.update("update app_user set enabled=false where id=?", id);
        assertTrue(sessions.rotate(first.refreshToken()).isEmpty());
        assertTrue(revoked(first.sessionId()));
    }

    @Test
    void concurrentRefreshAllowsOnlyOneRotationAndRevokesOnReuse() throws Exception {
        var first = sessions.create(user(true)).orElseThrow();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.concurrent.Callable<java.util.Optional<SessionService.Credentials>> task = () -> {
                if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout");
                return sessions.rotate(first.refreshToken());
            };
            var a = pool.submit(task);
            var b = pool.submit(task);
            start.countDown();
            var resultA = a.get(30, java.util.concurrent.TimeUnit.SECONDS);
            var resultB = b.get(30, java.util.concurrent.TimeUnit.SECONDS);
            assertNotEquals(resultA.isPresent(), resultB.isPresent());
            assertTrue(revoked(first.sessionId()));
            assertEquals(2, jdbc.queryForObject("select count(*) from refresh_token where session_id=?", Integer.class, first.sessionId()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Autowired AuthenticationService authentication;

    private String email(long id) {
        return jdbc.queryForObject("select email from app_user where id=?", String.class, id);
    }

    private com.stockpurchaseorder.backend.auth.dto.LoginRequest loginRequest(String email, String password) {
        return new com.stockpurchaseorder.backend.auth.dto.LoginRequest(email, password);
    }

    @Test
    void authenticationLoginReturnsSafeUserAndValidCredentials() {
        long id = user(true);
        String email = email(id);
        var result = authentication.login(loginRequest(" " + email.toUpperCase(java.util.Locale.ROOT) + " ", "test-only-password"));
        assertEquals(id, result.response().user().id());
        assertEquals(email, result.response().user().email());
        assertEquals(com.stockpurchaseorder.backend.auth.domain.Role.ADMIN, result.response().user().role());
        var jwt = access.decode(result.response().accessToken());
        assertEquals(Long.toString(id), jwt.getSubject());
        assertEquals(1, jdbc.queryForObject("select count(*) from refresh_token where token_digest=?", Integer.class, tokens.digest(result.refreshToken())));
    }

    @Test
    void invalidLoginDoesNotCreateSession() {
        long id = user(true);
        var error = assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> authentication.login(loginRequest(email(id), "wrong-password")));
        assertEquals("Invalid credentials", error.getMessage());
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_session where user_id=?", Integer.class, id));
    }

    @Test
    void unknownAndDisabledAccountsReturnSameError() {
        long id = user(false);
        var disabled = assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> authentication.login(loginRequest(email(id), "test-only-password")));
        var unknown = assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> authentication.login(loginRequest(java.util.UUID.randomUUID() + "@example.test", "test-only-password")));
        assertEquals("Invalid credentials", disabled.getMessage());
        assertEquals(disabled.getMessage(), unknown.getMessage());
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_session where user_id=?", Integer.class, id));
    }

    @Test
    void authenticationRefreshReturnsNewCredentialsAndRejectsReplay() {
        long id = user(true);
        var first = authentication.login(loginRequest(email(id), "test-only-password"));
        var second = authentication.refresh(first.refreshToken());
        assertEquals(first.response().user(), second.response().user());
        assertNotEquals(first.refreshToken(), second.refreshToken());
        assertNotEquals(first.response().accessToken(), second.response().accessToken());
        assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> authentication.refresh(first.refreshToken()));
        assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> authentication.refresh(second.refreshToken()));
    }

    @Test
    void malformedAndUnknownRefreshTokensAreRejected() {
        assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> authentication.refresh("invalid"));
        assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> authentication.refresh(tokens.generate()));
    }

    @Autowired org.springframework.web.context.WebApplicationContext web;
    @Autowired org.springframework.security.web.FilterChainProxy security;

    private org.springframework.test.web.servlet.MockMvc mvc() {
        return org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(web)
                .addFilters(security).build();
    }

    private jakarta.servlet.http.Cookie csrfCookie(org.springframework.test.web.servlet.MockMvc mvc) throws Exception {
        var response = mvc.perform(get("/api/auth/csrf").secure(true))
                .andExpect(status().isNoContent()).andReturn().getResponse();
        var cookie = response.getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        assertTrue(cookie.getSecure());
        assertFalse(cookie.isHttpOnly());
        return cookie;
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder loginHttp(String email, String password) {
        return post("/api/auth/login").secure(true).contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    @Test
    void httpLoginIssuesSecureCookieAndSafeJson() throws Exception {
        var mvc = mvc();
        var csrf = csrfCookie(mvc);
        long id = user(true);
        var response = mvc.perform(loginHttp(email(id), "test-only-password")
                .cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.id").value(id))
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse();
        var refresh = response.getCookie("__Secure-stockflow-refresh");
        assertNotNull(refresh);
        assertTrue(refresh.isHttpOnly());
        assertTrue(refresh.getSecure());
        assertEquals("/api/auth", refresh.getPath());
        assertTrue(response.getHeaders("Set-Cookie").stream().anyMatch(h -> h.contains("SameSite=Strict") && h.contains("__Secure-stockflow-refresh")));
        assertFalse(response.getContentAsString().contains(refresh.getValue()));
    }

    @Test
    void httpLoginRejectsMissingCsrf() throws Exception {
        mvc().perform(loginHttp(email(user(true)), "test-only-password"))
                .andExpect(status().isForbidden());
    }

    @Test
    void httpLoginRejectsIncorrectCsrf() throws Exception {
        var mvc = mvc();
        var csrf = csrfCookie(mvc);
        mvc.perform(loginHttp(email(user(true)), "test-only-password")
                .cookie(csrf).header("X-XSRF-TOKEN", "incorrect"))
                .andExpect(status().isForbidden());
    }

    @Test
    void httpLoginRejectsWrongPassword() throws Exception {
        var mvc = mvc();
        var csrf = csrfCookie(mvc);
        mvc.perform(loginHttp(email(user(true)), "wrong")
                .cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }

    @Test
    void httpRefreshRotatesAndRejectsReplay() throws Exception {
        var mvc = mvc();
        var csrf = csrfCookie(mvc);
        var first = mvc.perform(loginHttp(email(user(true)), "test-only-password")
                .cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("__Secure-stockflow-refresh");
        assertNotNull(first);
        var second = mvc.perform(post("/api/auth/refresh").secure(true).cookie(csrf, first)
                .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("__Secure-stockflow-refresh");
        assertNotNull(second);
        assertNotEquals(first.getValue(), second.getValue());
        mvc.perform(post("/api/auth/refresh").secure(true).cookie(csrf, first)
                .header("X-XSRF-TOKEN", csrf.getValue())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").secure(true).cookie(csrf, second)
                .header("X-XSRF-TOKEN", csrf.getValue())).andExpect(status().isUnauthorized());
    }

    @Test
    void httpRefreshRequiresCsrfAndOtherEndpointsRemainDenied() throws Exception {
        var mvc = mvc();
        mvc.perform(post("/api/auth/refresh").secure(true)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").secure(true)).andExpect(status().isUnauthorized());
    }

    @Test
    void httpMeAcceptsValidBearerToken() throws Exception {
        long id = user(true);
        var result = authentication.login(loginRequest(email(id), "test-only-password"));
        mvc().perform(get("/api/auth/me").secure(true)
                .header("Authorization", "Bearer " + result.response().accessToken()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(id)))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void httpMeRejectsRevokedSession() throws Exception {
        long id = user(true);
        var credentials = sessions.create(id).orElseThrow();
        sessions.revoke(credentials.sessionId(), id);
        mvc().perform(get("/api/auth/me").secure(true)
                .header("Authorization", "Bearer " + credentials.accessToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void httpMeRejectsDisabledAccount() throws Exception {
        long id = user(true);
        var credentials = sessions.create(id).orElseThrow();
        jdbc.update("update app_user set enabled=false where id=?", id);
        mvc().perform(get("/api/auth/me").secure(true)
                .header("Authorization", "Bearer " + credentials.accessToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void httpMeRejectsStaleRole() throws Exception {
        long id = user(true);
        var credentials = sessions.create(id).orElseThrow();
        jdbc.update("update app_user set role='APPROVER' where id=?", id);
        mvc().perform(get("/api/auth/me").secure(true)
                .header("Authorization", "Bearer " + credentials.accessToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void httpMeRejectsInvalidJwt() throws Exception {
        mvc().perform(get("/api/auth/me").secure(true)
                .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void httpLogoutRevokesSessionEvenWithInvalidBearer() throws Exception {
        var mvc = mvc();
        var csrf = csrfCookie(mvc);
        var credentials = sessions.create(user(true)).orElseThrow();
        var refresh = new jakarta.servlet.http.Cookie("__Secure-stockflow-refresh", credentials.refreshToken());
        var response = mvc.perform(post("/api/auth/logout").secure(true).cookie(csrf, refresh)
                .header("X-XSRF-TOKEN", csrf.getValue()).header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isNoContent()).andReturn().getResponse();
        assertEquals(0, response.getCookie("__Secure-stockflow-refresh").getMaxAge());
        assertTrue(revoked(credentials.sessionId()));
        mvc.perform(get("/api/auth/me").secure(true).header("Authorization", "Bearer " + credentials.accessToken()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").secure(true).cookie(csrf, refresh)
                .header("X-XSRF-TOKEN", csrf.getValue())).andExpect(status().isUnauthorized());
    }

    @Test
    void httpLogoutRequiresCsrf() throws Exception {
        var credentials = sessions.create(user(true)).orElseThrow();
        mvc().perform(post("/api/auth/logout").secure(true)
                .cookie(new jakarta.servlet.http.Cookie("__Secure-stockflow-refresh", credentials.refreshToken())))
                .andExpect(status().isForbidden());
        assertFalse(revoked(credentials.sessionId()));
    }

    @Test
    void httpLogoutIsIdempotentWithoutCookie() throws Exception {
        var mvc = mvc();
        var csrf = csrfCookie(mvc);
        mvc.perform(post("/api/auth/logout").secure(true).cookie(csrf)
                .header("X-XSRF-TOKEN", csrf.getValue())).andExpect(status().isNoContent());
    }

    @Test
    void logoutWithRotatedTokenRevokesSession() {
        var first = sessions.create(user(true)).orElseThrow();
        var second = sessions.rotate(first.refreshToken()).orElseThrow();
        sessions.revokeByRefreshToken(first.refreshToken());
        assertTrue(revoked(first.sessionId()));
        assertTrue(sessions.rotate(second.refreshToken()).isEmpty());
    }
    @Autowired com.stockpurchaseorder.backend.purchaseorder.service.PurchaseOrderService purchaseOrders;

    @Autowired com.stockpurchaseorder.backend.receiving.service.ReceivingService receiving;
    @Autowired com.stockpurchaseorder.backend.receiving.service.InventoryService inventory;
    private record ReceivingFixture(long orderId,String sku,long actor){}
    private ReceivingFixture receivingFixture(int quantity){
        String sku="REC-"+java.util.UUID.randomUUID();
        long supplierId=jdbc.queryForObject("insert into supplier(name) values (?) returning id",Long.class,"Receiving "+sku);
        jdbc.update("insert into product(sku,name,unit_price) values (?,?,?)",sku,"Receipt product",new java.math.BigDecimal("10.00"));
        jdbc.update("insert into supplier_product(supplier_id,sku,unit_price) values (?,?,?)",supplierId,sku,new java.math.BigDecimal("10.00"));
        var request=new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest(supplierId,
            java.util.List.of(new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest.Line(sku,quantity)));
        long id=purchaseOrders.create(request).id(), actor=user(true);
        purchaseOrders.submit(id,user(true));purchaseOrders.decide(id,user(true),null);
        return new ReceivingFixture(id,sku,actor);
    }
    private com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest receipt(String key,String sku,int quantity){
        return new com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest(key,java.util.List.of(
            new com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest.Line(sku,quantity)));
    }
    @Autowired com.stockpurchaseorder.backend.reporting.ReportingService reporting;

    @Test void dashboardInventoryAggregationPreservesStockSemantics(){
        var before=reporting.dashboard(false);
        var stocked=receivingFixture(5);
        receiving.receive(stocked.orderId(),stocked.actor(),receipt("dashboard-stock",stocked.sku(),2));
        var inactive=receivingFixture(5);
        receiving.receive(inactive.orderId(),inactive.actor(),receipt("dashboard-inactive",inactive.sku(),3));
        jdbc.update("update product set active=false where sku=?",inactive.sku());
        String missing="DASH-"+java.util.UUID.randomUUID();
        String zero="DASH-"+java.util.UUID.randomUUID();
        jdbc.update("insert into product(sku,name,unit_price) values (?,?,?)",missing,"No balance",new java.math.BigDecimal("10.00"));
        jdbc.update("insert into product(sku,name,unit_price) values (?,?,?)",zero,"Zero balance",new java.math.BigDecimal("10.00"));
        jdbc.update("insert into inventory_balance(sku,quantity_on_hand) values (?,0)",zero);

        var after=reporting.dashboard(false);
        assertEquals(before.inventory()+3,after.inventory());
        assertEquals(before.unitsOnHand()+5,after.unitsOnHand());
        assertEquals(before.outOfStock()+2,after.outOfStock());
        assertNull(after.employees());
        assertEquals(jdbc.queryForObject("select count(*) from product where active",Long.class).longValue(),after.inventory());
        assertEquals(jdbc.queryForObject("select coalesce(sum(quantity_on_hand),0) from inventory_balance",Long.class).longValue(),after.unitsOnHand());
        assertEquals(jdbc.queryForObject("select count(*) from product p left join inventory_balance b on p.sku=b.sku where p.active and coalesce(b.quantity_on_hand,0)=0",Long.class).longValue(),after.outOfStock());
    }

    @Test void reportsCommittedAndReceivedValuesWithoutCountingDrafts(){
        var f=receivingFixture(5);
        receiving.receive(f.orderId(),f.actor(),receipt("reporting",f.sku(),2));
        long supplier=jdbc.queryForObject("select supplier_id from purchase_order where id=?",Long.class,f.orderId());
        var day=java.time.LocalDate.now(java.time.ZoneId.of("Africa/Johannesburg"));
        // A second draft for this supplier must not contribute committed value.
        purchaseOrders.create(new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest(supplier,
            java.util.List.of(new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest.Line(f.sku(),3))));
        var report=reporting.procurement(day,day);
        var row=report.suppliers().stream().filter(s->s.supplierId()==supplier).findFirst().orElseThrow();
        assertEquals(2,row.orders());
        assertEquals(0,new java.math.BigDecimal("50").compareTo(row.committedValue()));
        assertEquals(0,new java.math.BigDecimal("20").compareTo(row.receivedValue()));
        assertEquals(0,new java.math.BigDecimal("30").compareTo(row.outstandingValue()));
        assertTrue(report.receiptsInPeriod()>=1);
        assertTrue(report.outstandingUnits()>=3);
        assertTrue(reporting.procurement(day.minusDays(2),day.minusDays(1)).suppliers().stream().noneMatch(s->s.supplierId()==supplier));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->reporting.procurement(day,day.minusDays(1)));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->reporting.procurement(day.minusDays(366),day));
    }
    @Test void reportingEndpointsRequireAuthenticationAndRestrictEmployeeCount() throws Exception {
        var mvc=mvc();
        mvc.perform(get("/api/reporting/dashboard")).andExpect(status().isUnauthorized());
        long admin=user(true),warehouse=user(true);
        jdbc.update("update app_user set role='WAREHOUSE_OFFICER' where id=?",warehouse);
        String a=sessions.create(admin).orElseThrow().accessToken(), w=sessions.create(warehouse).orElseThrow().accessToken();
        mvc.perform(get("/api/reporting/dashboard").header("Authorization","Bearer "+a)).andExpect(status().isOk()).andExpect(jsonPath("$.employees").isNumber());
        mvc.perform(get("/api/reporting/dashboard").header("Authorization","Bearer "+w)).andExpect(status().isOk()).andExpect(jsonPath("$.employees").doesNotExist());
        mvc.perform(get("/api/reporting/procurement").header("Authorization","Bearer "+w).param("from","2026-11-29").param("to","2026-11-28")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/reporting/procurement").header("Authorization","Bearer "+w)).andExpect(status().isOk()).andExpect(jsonPath("$.suppliers").isArray());
    }

    @Test void receivesPartialAndFullDeliveryExactlyOnce(){
        var f=receivingFixture(5);
        var first=receiving.receive(f.orderId(),f.actor(),receipt("first",f.sku(),2));
        assertEquals("PARTIALLY_RECEIVED",first.orderStatusAfter());
        assertEquals(3,first.lines().getFirst().outstandingQuantityAfter());
        assertEquals(first.id(),receiving.receive(f.orderId(),f.actor(),receipt("first",f.sku(),2)).id());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->receiving.receive(f.orderId(),f.actor(),receipt("first",f.sku(),1)));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->receiving.receive(f.orderId(),f.actor(),receipt("over",f.sku(),4)));
        assertEquals(2,inventory.list(0,10,f.sku()).content().getFirst().quantityOnHand());
        var last=receiving.receive(f.orderId(),f.actor(),receipt("last",f.sku(),3));
        assertEquals("RECEIVED",last.orderStatusAfter());
        assertEquals("RECEIVED",purchaseOrders.get(f.orderId()).status().name());
        assertEquals(5,purchaseOrders.get(f.orderId()).lines().getFirst().receivedQuantity());
        assertEquals(5,inventory.list(0,10,f.sku()).content().getFirst().quantityOnHand());
        assertEquals(2,receiving.history(f.orderId(),0,10).totalElements());
        assertEquals(2,inventory.movements(f.sku(),0,10).totalElements());
        assertEquals(f.actor(),last.recordedBy());
        assertEquals(last.id(),receiving.receive(f.orderId(),f.actor(),receipt("last",f.sku(),3)).id());
    }
    @Test void receiptHistoryPagesCompleteReceiptsWithStableOrdering(){
        var f=receivingFixture(8);
        var first=receiving.receive(f.orderId(),f.actor(),receipt("page-first",f.sku(),1));
        var second=receiving.receive(f.orderId(),f.actor(),receipt("page-second",f.sku(),2));
        var third=receiving.receive(f.orderId(),f.actor(),receipt("page-third",f.sku(),5));
        // Tie timestamps explicitly so the ID tie-breaker is exercised.
        jdbc.update("update receipt set recorded_at=TIMESTAMPTZ '2026-01-01 00:00:00+00' where purchase_order_id=?",f.orderId());
        var page=receiving.history(f.orderId(),0,2);
        assertEquals(3,page.totalElements());
        assertEquals(2,page.totalPages());
        assertEquals(java.util.List.of(third.id(),second.id()),page.content().stream().map(x->x.id()).toList());
        assertEquals(third.lines(),page.content().getFirst().lines());
        assertEquals(third.recordedBy(),page.content().getFirst().recordedBy());
        assertEquals(second.orderStatusAfter(),page.content().get(1).orderStatusAfter());
        assertEquals(first.id(),receiving.history(f.orderId(),1,2).content().getFirst().id());
        assertTrue(receiving.history(f.orderId(),2,2).content().isEmpty());
        assertEquals(3,receiving.history(f.orderId(),2,2).totalElements());
    }

    @Test void receiptHistoryDoesNotSplitMultipleLinesAcrossPages(){
        var f=receivingFixture(5);
        long supplier=jdbc.queryForObject("select supplier_id from purchase_order where id=?",Long.class,f.orderId());
        String otherSku="REC-"+java.util.UUID.randomUUID();
        jdbc.update("insert into product(sku,name,unit_price) values (?,?,?)",otherSku,"Second product",new java.math.BigDecimal("10.00"));
        jdbc.update("insert into supplier_product(supplier_id,sku,unit_price) values (?,?,?)",supplier,otherSku,new java.math.BigDecimal("10.00"));
        var request=new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest(supplier,
            java.util.List.of(new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest.Line(f.sku(),5),
                new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest.Line(otherSku,5)));
        long order=purchaseOrders.create(request).id();
        purchaseOrders.submit(order,user(true));purchaseOrders.decide(order,user(true),null);
        var delivery=new com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest("multi",java.util.List.of(
            new com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest.Line(f.sku(),2),
            new com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest.Line(otherSku,3)));
        var first=receiving.receive(order,f.actor(),delivery);
        var second=receiving.receive(order,f.actor(),receipt("later",f.sku(),1));
        jdbc.update("update receipt set recorded_at=TIMESTAMPTZ '2026-01-01 00:00:00+00' where purchase_order_id=?",order);
        assertEquals(second.id(),receiving.history(order,0,1).content().getFirst().id());
        var page=receiving.history(order,1,1);
        assertEquals(2,page.totalElements());
        assertEquals(1,page.content().size());
        assertEquals(first.id(),page.content().getFirst().id());
        assertEquals(first.lines(),page.content().getFirst().lines());
        assertEquals(2,page.content().getFirst().lines().size());
    }

    @Test void rejectsInvalidReceiptWithoutAnyStockChanges(){
        var f=receivingFixture(3);
        var bad=new com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest("bad",java.util.List.of(
            new com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest.Line(f.sku(),1),
            new com.stockpurchaseorder.backend.receiving.dto.ReceiptRequest.Line("UNKNOWN",1)));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->receiving.receive(f.orderId(),f.actor(),bad));
        assertEquals(0,inventory.list(0,10,f.sku()).content().getFirst().quantityOnHand());
        assertEquals(0,receiving.history(f.orderId(),0,10).totalElements());
        assertEquals(0,inventory.movements(f.sku(),0,10).totalElements());
    }
    @Test void concurrentReceiptRetryDoesNotDoubleCount() throws Exception {
        var f=receivingFixture(5);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try{
            var a=pool.submit(()->receiving.receive(f.orderId(),f.actor(),receipt("same",f.sku(),2)));
            var b=pool.submit(()->receiving.receive(f.orderId(),f.actor(),receipt("same",f.sku(),2)));
            assertEquals(a.get(30,java.util.concurrent.TimeUnit.SECONDS).id(),b.get(30,java.util.concurrent.TimeUnit.SECONDS).id());
            assertEquals(2,inventory.list(0,10,f.sku()).content().getFirst().quantityOnHand());
        }finally{pool.shutdownNow();}
    }
    @Test void receiptHttpRequiresWarehousePermissionAndCsrf() throws Exception {
        var f=receivingFixture(2);
        var mvc=mvc();var csrf=csrfCookie(mvc);
        long buyer=user(true), warehouse=user(true);
        jdbc.update("update app_user set role='PURCHASING_OFFICER' where id=?",buyer);
        jdbc.update("update app_user set role='WAREHOUSE_OFFICER' where id=?",warehouse);
        String buyerToken=sessions.create(buyer).orElseThrow().accessToken(), warehouseToken=sessions.create(warehouse).orElseThrow().accessToken();
        String path="/api/purchase-orders/"+f.orderId()+"/receipts";
        String body="{\"idempotencyKey\":\"http\",\"lines\":[{\"sku\":\""+f.sku()+"\",\"quantity\":2}]}";
        mvc.perform(post(path).header("Authorization","Bearer "+warehouseToken).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post(path).cookie(csrf).header("X-XSRF-TOKEN",csrf.getValue()).header("Authorization","Bearer "+buyerToken).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post(path).cookie(csrf).header("X-XSRF-TOKEN",csrf.getValue()).header("Authorization","Bearer "+warehouseToken).contentType("application/json").content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.orderStatusAfter").value("RECEIVED"));
        mvc.perform(get(path).header("Authorization","Bearer "+buyerToken)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/inventory").param("search",f.sku()).header("Authorization","Bearer "+warehouseToken)).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].quantityOnHand").value(2));
    }

    @Test
    void approvalAuditPersistsAgainstMigratedPostgresSchema() {
        String sku="APP-"+java.util.UUID.randomUUID();
        long supplierId=jdbc.queryForObject("insert into supplier(name) values (?) returning id",Long.class,"Approval supplier "+sku);
        jdbc.update("insert into product(sku,name,unit_price) values (?,?,?)",sku,"Approval test",new java.math.BigDecimal("10.00"));
        jdbc.update("insert into supplier_product(supplier_id,sku,unit_price) values (?,?,?)",supplierId,sku,new java.math.BigDecimal("10.00"));
        var request=new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest(supplierId,
            java.util.List.of(new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest.Line(sku,2)));
        long buyer=user(true), reviewer=user(true);
        long id=purchaseOrders.create(request).id();
        assertEquals("PENDING_APPROVAL",purchaseOrders.submit(id,buyer).status().name());
        assertEquals("APPROVED",purchaseOrders.decide(id,reviewer,null).status().name());
        assertEquals(buyer,jdbc.queryForObject("select submitted_by from purchase_order where id=?",Long.class,id));
        assertEquals(reviewer,jdbc.queryForObject("select decided_by from purchase_order where id=?",Long.class,id));
        assertEquals(Boolean.TRUE,jdbc.queryForObject("select submitted_at is not null and decided_at is not null from purchase_order where id=?",Boolean.class,id));
        long rejected=purchaseOrders.create(request).id();
        purchaseOrders.submit(rejected,buyer);
        purchaseOrders.decide(rejected,reviewer,"Budget exceeded");
        assertEquals("Budget exceeded",jdbc.queryForObject("select rejection_reason from purchase_order where id=?",String.class,rejected));
        assertEquals(1,jdbc.queryForObject("select count(*) from flyway_schema_history where success and version='7'",Integer.class));
    }

    @Test
    void createsDraftAgainstMigratedPostgresSchemaWithPriceSnapshot() {
        String sku="PO-"+java.util.UUID.randomUUID();
        long supplierId=jdbc.queryForObject("insert into supplier(name) values ('Order test supplier') returning id",Long.class);
        jdbc.update("insert into product(sku,name,unit_price) values (?,?,?)",sku,"Test paint",new java.math.BigDecimal("115.00"));
        jdbc.update("insert into supplier_product(supplier_id,sku,unit_price) values (?,?,?)",supplierId,sku,new java.math.BigDecimal("115.00"));
        var request=new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest(supplierId,
            java.util.List.of(new com.stockpurchaseorder.backend.purchaseorder.dto.CreatePurchaseOrderRequest.Line(sku,2)));
        var response=purchaseOrders.create(request);
        assertEquals(new java.math.BigDecimal("230.00"),response.total());
        assertEquals(supplierId,jdbc.queryForObject("select supplier_id from purchase_order where id=?",Long.class,response.id()));
        assertEquals(new java.math.BigDecimal("115.00"),jdbc.queryForObject(
            "select unit_price from purchase_order_line where purchase_order_id=? and sku=?",java.math.BigDecimal.class,response.id(),sku));
        jdbc.update("update product set unit_price=130.00 where sku=?",sku);
        assertEquals(new java.math.BigDecimal("230.00"),purchaseOrders.get(response.id()).total());
    }

    @Autowired org.springframework.transaction.PlatformTransactionManager demoTransactionManager;

    @Test
    void restoresOnlyReservedDemoAccountsAndPreservesOtherRecords() {
        new org.springframework.transaction.support.TransactionTemplate(demoTransactionManager).executeWithoutResult(tx->{
            long privateId=user(true);
            var privateHash=jdbc.queryForObject("select password_hash from app_user where id=?",String.class,privateId);
            var provisioner=new DemoAccountProvisioner(jdbc,passwords);
            provisioner.restore();
            for(var entry:DemoAccounts.ROLES.entrySet()){
                var row=jdbc.queryForMap("select id,password_hash,role,enabled from app_user where email=?",entry.getKey());
                assertEquals(entry.getValue().name(),row.get("role"));
                assertEquals(true,row.get("enabled"));
                assertTrue(passwords.matches(DemoAccounts.PASSWORD,(String)row.get("password_hash")));
                // Demo access is disabled in the regular test profile.
                assertTrue(sessions.create(((Number)row.get("id")).longValue()).isEmpty());
            }
            // A second healthy startup must not replace valid salted password hashes.
            var originalHashes = new java.util.HashMap<String,String>();
            for (String email : DemoAccounts.ROLES.keySet()) {
                originalHashes.put(email, jdbc.queryForObject("select password_hash from app_user where email=?",String.class,email));
            }
            provisioner.restore();
            for (String email : DemoAccounts.ROLES.keySet()) {
                assertEquals(originalHashes.get(email), jdbc.queryForObject("select password_hash from app_user where email=?",String.class,email));
            }
            jdbc.update("update app_user set enabled=false,role='APPROVER',password_hash=? where email=?",
                passwords.encode("changed-test-password"),"buyer@stockflow-demo.example");
            provisioner.restore();
            var buyer=jdbc.queryForMap("select role,enabled,password_hash from app_user where email='buyer@stockflow-demo.example'");
            assertEquals("PURCHASING_OFFICER",buyer.get("role"));
            assertEquals(true,buyer.get("enabled"));
            assertTrue(passwords.matches(DemoAccounts.PASSWORD,(String)buyer.get("password_hash")));
            assertEquals(privateHash,jdbc.queryForObject("select password_hash from app_user where id=?",String.class,privateId));
            tx.setRollbackOnly();
        });
    }
}
