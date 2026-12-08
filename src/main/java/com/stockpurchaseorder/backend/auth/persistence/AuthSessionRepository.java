package com.stockpurchaseorder.backend.auth.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {
    // Project only the email; session and account state are checked in a single statement.
    @Query("""
            select u.email from AuthSession s, AppUser u
            where s.id = :sessionId and s.userId = :userId and u.id = s.userId
              and s.revokedAt is null and s.createdAt <= :now and s.expiresAt > :now
              and u.enabled = true and u.role = :role
            """)
    Optional<String> findActiveAccountEmail(
            @Param("sessionId") UUID sessionId, @Param("userId") Long userId,
            @Param("now") java.time.Instant now,
            @Param("role") com.stockpurchaseorder.backend.auth.domain.Role role);

    @Modifying
    @Query("update AuthSession s set s.revokedAt = :now where s.userId = :userId and s.revokedAt is null")
    int revokeAllForUser(@Param("userId") Long userId, @Param("now") java.time.Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.id = :id")
    Optional<AuthSession> findForUpdate(@Param("id") UUID id);
}
