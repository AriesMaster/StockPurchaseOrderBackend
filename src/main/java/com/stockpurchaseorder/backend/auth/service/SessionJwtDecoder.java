package com.stockpurchaseorder.backend.auth.service;

import com.stockpurchaseorder.backend.auth.domain.Role;
import com.stockpurchaseorder.backend.auth.persistence.AuthSessionRepository;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;

@Component
public class SessionJwtDecoder implements JwtDecoder {
    @org.springframework.beans.factory.annotation.Value("${stockflow.demo.enabled:false}")
    private boolean demoEnabled;
    private final AccessTokenService access;
    private final AuthSessionRepository sessions;

    public SessionJwtDecoder(AccessTokenService access, AuthSessionRepository sessions) {
        this.access = access;
        this.sessions = sessions;
    }

    @Override
    @Transactional(readOnly = true)
    public Jwt decode(String token) {
        Jwt jwt = access.decode(token);
        long id = Long.parseLong(jwt.getSubject());
        UUID sessionId = UUID.fromString(jwt.getClaimAsString("sid"));
        sessions.findActiveAccountEmail(sessionId, id, Instant.now(), Role.valueOf(jwt.getClaimAsString("role")))
                .filter(email -> demoEnabled || !DemoAccounts.reserved(email))
                .orElseThrow(() -> new BadJwtException("Invalid session or account"));
        return jwt;
    }
}
