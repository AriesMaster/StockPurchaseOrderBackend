package com.stockpurchaseorder.backend.auth.config;

import com.stockpurchaseorder.backend.auth.domain.Role;
import com.stockpurchaseorder.backend.auth.persistence.AppUser;
import com.stockpurchaseorder.backend.auth.persistence.AppUserRepository;
import com.stockpurchaseorder.backend.auth.service.DatabaseUserDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DatabaseAuthenticationTest {
    private final AppUserRepository repository = mock(AppUserRepository.class);
    private final SecurityConfig config = new SecurityConfig();
    private final org.springframework.security.crypto.password.PasswordEncoder encoder = config.passwordEncoder();
    private final org.springframework.security.authentication.AuthenticationManager manager =
            config.authenticationManager(new DatabaseUserDetailsService(repository), encoder);

    private void account(boolean enabled) {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(42L);
        when(user.getEmail()).thenReturn("admin@example.com");
        when(user.getRole()).thenReturn(Role.ADMIN);
        when(user.isEnabled()).thenReturn(enabled);
        when(user.getPasswordHash()).thenReturn(encoder.encode("test-password"));
        when(repository.findByEmail("admin@example.com")).thenReturn(Optional.of(user));
    }

    @Test
    void authenticatesNormalizedEmailAndAssignsRole() {
        account(true);
        var result = manager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(" ADMIN@example.com ", "test-password"));
        assertTrue(result.isAuthenticated());
        assertTrue(result.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
        var principal = assertInstanceOf(DatabaseUserDetailsService.AccountPrincipal.class, result.getPrincipal());
        assertEquals(42L, principal.accountId());
        assertNull(principal.getPassword());
        assertNull(result.getCredentials());
        verify(repository, times(1)).findByEmail("admin@example.com");
    }

    @Test
    void rejectsWrongPassword() {
        account(true);
        assertThrows(BadCredentialsException.class, () -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("admin@example.com", "wrong")));
    }

    @Test
    void rejectsDisabledAccount() {
        account(false);
        assertThrows(DisabledException.class, () -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("admin@example.com", "test-password")));
    }

    @Test
    void rejectsUnknownAccount() {
        when(repository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());
        assertThrows(BadCredentialsException.class, () -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("unknown@example.com", "test-password")));
    }
    @Test
    void loginReusesAuthenticatedIdAndStillChecksSessionCreation() {
        account(true);
        var sessions = mock(com.stockpurchaseorder.backend.auth.service.SessionService.class);
        var access = new com.stockpurchaseorder.backend.auth.service.AccessTokenService(
                new byte[32], java.time.Clock.systemUTC());
        when(sessions.create(42L)).thenReturn(Optional.empty());
        var authentication = new com.stockpurchaseorder.backend.auth.service.AuthenticationService(
                manager, repository, sessions, access);

        assertThrows(BadCredentialsException.class, () -> authentication.login(
                new com.stockpurchaseorder.backend.auth.dto.LoginRequest(" ADMIN@example.com ", "test-password")));
        verify(repository, times(1)).findByEmail("admin@example.com");
        verify(sessions).create(42L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void successfulLoginDoesNotRepeatEmailLookup() {
        account(true);
        var sessions = mock(com.stockpurchaseorder.backend.auth.service.SessionService.class);
        var access = new com.stockpurchaseorder.backend.auth.service.AccessTokenService(
                new byte[32], java.time.Clock.systemUTC());
        var sessionId = java.util.UUID.randomUUID();
        String jwt = access.issue(42L, sessionId, Role.ADMIN);
        when(sessions.create(42L)).thenReturn(Optional.of(
                new com.stockpurchaseorder.backend.auth.service.SessionService.Credentials(jwt, "test-refresh", sessionId)));
        var account = repository.findByEmail("admin@example.com");
        when(repository.findById(42L)).thenReturn(account);
        clearInvocations(repository);
        var authentication = new com.stockpurchaseorder.backend.auth.service.AuthenticationService(
                manager, repository, sessions, access);

        var result = authentication.login(
                new com.stockpurchaseorder.backend.auth.dto.LoginRequest("admin@example.com", "test-password"));
        assertEquals(jwt, result.response().accessToken());
        assertEquals("test-refresh", result.refreshToken());
        verify(repository, times(1)).findByEmail("admin@example.com");
        verify(repository, times(1)).findById(42L);
        verify(sessions).create(42L);
        verifyNoMoreInteractions(repository);
    }
}
