package com.stockpurchaseorder.backend.auth.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.HashMap;
import java.util.Map;
import java.util.Collections;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name="stockflow.demo.enabled", havingValue="true")
public class DemoAccountProvisioner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    public DemoAccountProvisioner(JdbcTemplate jdbc, PasswordEncoder passwords) {
        this.jdbc=jdbc; this.passwords=passwords;
    }

    /** Restore only the reserved identities, leaving all business data and other accounts intact. */
    @Transactional
    public void restore() {
        jdbc.execute("LOCK TABLE app_user IN SHARE ROW EXCLUSIVE MODE");
        // Fetch only reserved identities in one round trip while retaining the existing lock.
        var emails = DemoAccounts.ROLES.keySet().toArray(String[]::new);
        String placeholders = String.join(",", Collections.nCopies(emails.length, "?"));
        Map<String, Existing> accounts = new HashMap<>();
        jdbc.query("select email,id,password_hash,role,enabled from app_user where email in (" + placeholders + ")",
            rs -> {
                accounts.put(rs.getString("email"), new Existing(rs.getLong("id"),
                    rs.getString("password_hash"), rs.getString("role"), rs.getBoolean("enabled")));
            }, (Object[]) emails);
        DemoAccounts.ROLES.forEach((email,role)->{
            var user=accounts.get(email);
            if(user==null) {
                jdbc.update("insert into app_user(email,password_hash,role,enabled) values (?,?,?,true)",
                    email,passwords.encode(DemoAccounts.PASSWORD),role.name());
            } else {
                if(!user.enabled() || !role.name().equals(user.role()) || user.hash()==null ||
                    !passwords.matches(DemoAccounts.PASSWORD,user.hash())) {
                    jdbc.update("update app_user set password_hash=?,role=?,enabled=true where id=?",
                        passwords.encode(DemoAccounts.PASSWORD),role.name(),user.id());
                    jdbc.update("update auth_session set revoked_at=now() where user_id=? and revoked_at is null",user.id());
                }
            }
        });
    }
    private record Existing(long id,String hash,String role,boolean enabled){}
}
