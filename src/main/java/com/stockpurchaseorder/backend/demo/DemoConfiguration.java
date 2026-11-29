package com.stockpurchaseorder.backend.demo;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("demo")
public class DemoConfiguration {
    @Bean
    @DependsOn("flywayInitializer")
    DemoDataset demoDataset(JdbcTemplate jdbc, PlatformTransactionManager manager) {
        var dataset=new DemoDataset(jdbc);
        new TransactionTemplate(manager).executeWithoutResult(status->dataset.initialize());
        return dataset;
    }
    @Bean
    SecurityFilterChain demoSecurity(HttpSecurity http, DemoDataset initializedDataset) throws Exception {
        // No unsafe methods are permitted, including login or logout; avoid creating CSRF sessions.
        return http.csrf(AbstractHttpConfigurer::disable).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .formLogin(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(a->a.requestMatchers(HttpMethod.GET,
                "/actuator/health","/api/demo/status","/api/suppliers","/api/suppliers/*","/api/suppliers/*/products",
                "/api/products","/api/products/*","/api/purchase-orders","/api/purchase-orders/*",
                "/api/purchase-orders/*/receipts","/api/inventory","/api/inventory/*/movements",
                "/api/reporting/dashboard","/api/reporting/procurement").permitAll().anyRequest().denyAll()).build();
    }
}
