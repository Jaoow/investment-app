package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.application.dto.request.UserLoginRequest;
import dev.jaoow.investmentapp.application.dto.response.UserLoginResponse;
import dev.jaoow.investmentapp.application.dto.response.AuthSessionResponse;
import dev.jaoow.investmentapp.application.exception.ResourceNotFoundException;
import dev.jaoow.investmentapp.application.service.PortfolioService;
import dev.jaoow.investmentapp.domain.entity.user.AuthSession;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.domain.repository.PortfolioRepository;
import dev.jaoow.investmentapp.domain.repository.user.AuthSessionRepository;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import dev.jaoow.investmentapp.domain.repository.user.PasswordResetChallengeRepository;
import dev.jaoow.investmentapp.domain.repository.user.EmailVerificationChallengeRepository;
import dev.jaoow.investmentapp.infrastructure.security.JwtService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserService userService;
    private final AuthSessionRepository authSessionRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetChallengeRepository resetChallenges;
    private final EmailVerificationChallengeRepository emailChallenges;
    private final PortfolioService portfolioService;
    private final PortfolioRepository portfolioRepository;
    private final Clock clock;

    public AuthService(JwtService jwtService, AuthenticationManager authenticationManager, UserService userService,
                       AuthSessionRepository authSessionRepository, UserRepository userRepository,
                       PasswordEncoder passwordEncoder, PasswordResetChallengeRepository resetChallenges,
                       EmailVerificationChallengeRepository emailChallenges, PortfolioService portfolioService,
                       PortfolioRepository portfolioRepository, Clock clock) {
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.userService = userService;
        this.authSessionRepository = authSessionRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.resetChallenges = resetChallenges;
        this.emailChallenges = emailChallenges;
        this.portfolioService = portfolioService;
        this.portfolioRepository = portfolioRepository;
        this.clock = clock;
    }

    @Transactional
    public UserLoginResponse login(UserLoginRequest loginRequest) {
        userRepository.findByEmailForUpdate(loginRequest.getEmail());
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        loginRequest.getEmail(), loginRequest.getPassword()
                )
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        UserDetails principal = (UserDetails) authentication.getPrincipal();
        return createSession(userService.findUserByEmail(principal.getUsername()));
    }

    UserLoginResponse createSession(User user) {
        UserDetails principal = userService.loadUserByUsername(user.getEmail());
        UUID sessionId = UUID.randomUUID();
        Instant now = clock.instant();
        String refreshToken = jwtService.generateRefreshToken(principal, sessionId);

        AuthSession session = new AuthSession();
        session.setId(sessionId);
        session.setUser(user);
        session.setRefreshTokenHash(hashToken(refreshToken));
        session.setExpiresAt(now.plusMillis(jwtService.getRefreshExpirationMillis()));
        session.setCreatedAt(now);
        authSessionRepository.save(session);

        return new UserLoginResponse(jwtService.generateToken(principal, sessionId), refreshToken);
    }

    @Transactional
    public void changePassword(String email, String currentPassword, String newPassword) {
        User user = userRepository.findByEmailForUpdate(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials.");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        resetChallenges.deleteForUser(user.getId());
        emailChallenges.deleteForUser(user.getId());
        authSessionRepository.revokeAllForUser(user.getId(), clock.instant());
    }

    @Transactional(readOnly = true)
    public List<AuthSessionResponse> listSessions(String email, String accessToken) {
        UUID currentSessionId = accessToken == null ? null : jwtService.extractSessionId(accessToken);
        return authSessionRepository.findByUserEmailAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(email, clock.instant())
                .stream().map(session -> new AuthSessionResponse(session.getId(), session.getCreatedAt(), session.getExpiresAt(),
                        session.getId().equals(currentSessionId)))
                .toList();
    }

    @Transactional
    public void revokeSession(String email, UUID sessionId, String password) {
        User user = userRepository.findByEmailForUpdate(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials.");
        }
        AuthSession session = authSessionRepository.findOwnedByIdForUpdate(sessionId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Session not found."));
        if (session.getRevokedAt() == null) {
            session.setRevokedAt(clock.instant());
        }
    }

    @Transactional
    public void deleteAccount(String email, String password) {
        User user = userRepository.findByEmailForUpdate(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials.");
        }
        List<Long> rootPortfolioIds = portfolioRepository.findByUser(user).stream()
                .filter(portfolio -> portfolio.getParentPortfolioId() == null)
                .map(Portfolio::getId).toList();
        rootPortfolioIds.forEach(portfolioService::deletePortfolio);
        userRepository.flush();
        userRepository.deleteRoleAssignments(user.getId());
        userRepository.deleteAccountRecord(user.getId());
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public UserLoginResponse refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank() || !jwtService.isRefreshToken(refreshToken)) {
            throw invalidRefreshToken();
        }

        String email = jwtService.extractUsername(refreshToken);
        UserDetails principal = loadRefreshPrincipal(email);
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
        UserDetails principal = loadRefreshPrincipal(email);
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

    private UserDetails loadRefreshPrincipal(String email) {
        try {
            return userService.loadUserByUsername(email);
        } catch (UsernameNotFoundException ex) {
            throw invalidRefreshToken();
        }
    }

    private BadCredentialsException invalidRefreshToken() {
        return new BadCredentialsException("Invalid refresh token.");
    }
}
