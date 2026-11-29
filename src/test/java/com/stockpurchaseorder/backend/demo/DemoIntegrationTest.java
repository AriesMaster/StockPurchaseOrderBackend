package com.stockpurchaseorder.backend.demo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.context.WebApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles({"test","demo"})
class DemoIntegrationTest {
 @Container static final PostgreSQLContainer postgres=new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("stockflow_demo_test").withInitScript("demo-test-init.sql");
 @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
  r.add("spring.datasource.url",postgres::getJdbcUrl);r.add("spring.datasource.username",postgres::getUsername);r.add("spring.datasource.password",postgres::getPassword);
  r.add("spring.flyway.url",postgres::getJdbcUrl);r.add("spring.flyway.user",postgres::getUsername);r.add("spring.flyway.password",postgres::getPassword);
  r.add("spring.flyway.enabled",()->true);r.add("spring.jpa.hibernate.ddl-auto",()->"validate");
 }
 @Autowired WebApplicationContext context;
 @Autowired jakarta.servlet.Filter springSecurityFilterChain;
 @Autowired JdbcTemplate jdbc;
 @Test void guestReadsSeededDataButCannotWriteOrReadEmployees() throws Exception{
  var mvc=MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();
  mvc.perform(get("/api/demo/status")).andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("read-only-demo"));
  mvc.perform(get("/api/reporting/dashboard")).andExpect(status().isOk()).andExpect(jsonPath("$.orders").value(6)).andExpect(jsonPath("$.employees").doesNotExist()).andExpect(jsonPath("$.unitsOnHand").value(22));
  mvc.perform(get("/api/inventory")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(6));
  mvc.perform(get("/api/purchase-orders")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(6));
  mvc.perform(get("/api/employees")).andExpect(status().isForbidden());
  mvc.perform(post("/api/auth/login").contentType("application/json").content("{}")).andExpect(status().isForbidden());
  mvc.perform(post("/api/purchase-orders").contentType("application/json").content("{}")).andExpect(status().isForbidden());
  mvc.perform(patch("/api/purchase-orders/1/approve")).andExpect(status().isForbidden());
  assertEquals(6,jdbc.queryForObject("select count(*) from purchase_order",Integer.class));
  assertEquals(0,jdbc.queryForObject("select count(*) from app_user where enabled",Integer.class));
  assertEquals(0,jdbc.queryForObject("select count(*) from auth_session",Integer.class));
 }
}
