package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.application.dto.request.UserLoginRequest;
import dev.jaoow.investmentapp.application.dto.response.UserLoginResponse;
import dev.jaoow.investmentapp.domain.entity.user.AuthSession;
import dev.jaoow.investmentapp.domain.repository.user.AuthSessionRepository;
import dev.jaoow.investmentapp.infrastructure.security.JwtService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class AuthService {

    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserService userService;
    private final AuthSessionRepository authSessionRepository;
    private final Clock clock;

    public AuthService(JwtService jwtService, AuthenticationManager authenticationManager, UserService userService,
                       AuthSessionRepository authSessionRepository, Clock clock) {
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.userService = userService;
        this.authSessionRepository = authSessionRepository;
        this.clock = clock;
    }

    @Transactional
    public UserLoginResponse login(UserLoginRequest loginRequest) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        loginRequest.getEmail(), loginRequest.getPassword()
                )
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        UserDetails principal = (UserDetails) authentication.getPrincipal();
        UUID sessionId = UUID.randomUUID();
        Instant now = clock.instant();
        String refreshToken = jwtService.generateRefreshToken(principal, sessionId);

        AuthSession session = new AuthSession();
        session.setId(sessionId);
        session.setUser(userService.findUserByEmail(principal.getUsername()));
        session.setRefreshTokenHash(hashToken(refreshToken));
        session.setExpiresAt(now.plusMillis(jwtService.getRefreshExpirationMillis()));
        session.setCreatedAt(now);
        authSessionRepository.save(session);

        return new UserLoginResponse(jwtService.generateToken(principal, sessionId), refreshToken);
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public UserLoginResponse refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank() || !jwtService.isRefreshToken(refreshToken)) {
            throw invalidRefreshToken();
        }

        String email = jwtService.extractUsername(refreshToken);
        UserDetails principal = userService.loadUserByUsername(email);
        if (!jwtService.isRefreshTokenValid(refreshToken, principal)) {
            throw invalidRefreshToken();
        }

        UUID sessionId = jwtService.extractSessionId(refreshToken);
        if (sessionId == null) {
            throw invalidRefreshToken();
        }
        AuthSession session = authSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(this::invalidRefreshToken);
        Instant now = clock.instant();
        if (!session.getUser().getEmail().equals(email)
                || session.getRevokedAt() != null
                || !session.getExpiresAt().isAfter(now)) {
            throw invalidRefreshToken();
        }
        if (!MessageDigest.isEqual(
                session.getRefreshTokenHash().getBytes(StandardCharsets.US_ASCII),
                hashToken(refreshToken).getBytes(StandardCharsets.US_ASCII))) {
            session.setRevokedAt(now);
            authSessionRepository.save(session);
            throw invalidRefreshToken();
        }

        String nextRefreshToken = jwtService.generateRefreshToken(principal, sessionId);
        session.setRefreshTokenHash(hashToken(nextRefreshToken));
        session.setExpiresAt(now.plusMillis(jwtService.getRefreshExpirationMillis()));
        authSessionRepository.save(session);

        return new UserLoginResponse(jwtService.generateToken(principal, sessionId), nextRefreshToken);
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank() || !jwtService.isRefreshToken(refreshToken)) {
            throw invalidRefreshToken();
        }

        String email = jwtService.extractUsername(refreshToken);
        UserDetails principal = userService.loadUserByUsername(email);
        if (!jwtService.isRefreshTokenValid(refreshToken, principal)) {
            throw invalidRefreshToken();
        }
        UUID sessionId = jwtService.extractSessionId(refreshToken);
        if (sessionId == null) {
            throw invalidRefreshToken();
        }
        AuthSession session = authSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(this::invalidRefreshToken);
        if (!session.getUser().getEmail().equals(email)) {
            throw invalidRefreshToken();
        }
        if (session.getRevokedAt() == null) {
            session.setRevokedAt(clock.instant());
            authSessionRepository.save(session);
        }
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }

    private BadCredentialsException invalidRefreshToken() {
        return new BadCredentialsException("Invalid refresh token.");
    }
}
