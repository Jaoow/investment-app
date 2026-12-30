package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.application.exception.InvalidPasswordResetTokenException;
import dev.jaoow.investmentapp.application.exception.VerificationDeliveryUnavailableException;
import dev.jaoow.investmentapp.domain.entity.user.EmailVerification;
import dev.jaoow.investmentapp.domain.entity.user.PasswordResetChallenge;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.repository.user.AuthSessionRepository;
import dev.jaoow.investmentapp.domain.repository.user.PasswordResetChallengeRepository;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import dev.jaoow.investmentapp.domain.repository.user.EmailVerificationChallengeRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class PasswordResetService {
    private final UserRepository userRepository;
    private final PasswordResetChallengeRepository challenges;
    private final AuthSessionRepository sessions;
    private final EmailVerificationChallengeRepository emailChallenges;
    private final PasswordResetEmailSender sender;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(UserRepository userRepository, PasswordResetChallengeRepository challenges,
                                AuthSessionRepository sessions, EmailVerificationChallengeRepository emailChallenges, PasswordResetEmailSender sender,
                                PasswordEncoder passwordEncoder, Clock clock) {
        this.userRepository = userRepository;
        this.challenges = challenges;
        this.sessions = sessions;
        this.emailChallenges = emailChallenges;
        this.sender = sender;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional
    public void request(String email) {
        if (!sender.isAvailable()) {
            throw new VerificationDeliveryUnavailableException();
        }
        User user = userRepository.findByEmailForUpdate(email).orElse(null);
        if (user == null || user.getEmailVerification() == EmailVerification.UNVERIFIED) {
            return;
        }
        challenges.deleteForUser(user.getId());
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        PasswordResetChallenge challenge = new PasswordResetChallenge();
        challenge.setId(UUID.randomUUID());
        challenge.setUser(user);
        challenge.setTokenHash(hash(token));
        challenge.setExpiresAt(clock.instant().plus(Duration.ofHours(1)));
        challenges.save(challenge);
        sender.send(user.getEmail(), token);
    }

    @Transactional
    public void confirm(String token, String newPassword) {
        String tokenHash = hash(token);
        Long userId = challenges.findUserIdByTokenHash(tokenHash).orElseThrow(InvalidPasswordResetTokenException::new);
        User user = userRepository.findByIdForUpdate(userId).orElseThrow(InvalidPasswordResetTokenException::new);
        PasswordResetChallenge challenge = challenges.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(InvalidPasswordResetTokenException::new);
        if (challenge.getConsumedAt() != null || !challenge.getExpiresAt().isAfter(clock.instant())) {
            throw new InvalidPasswordResetTokenException();
        }
        challenge.setConsumedAt(clock.instant());
        user.setPassword(passwordEncoder.encode(newPassword));
        emailChallenges.deleteForUser(userId);
        sessions.revokeAllForUser(userId, clock.instant());
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }
}