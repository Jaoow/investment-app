package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.application.exception.InvalidVerificationTokenException;
import dev.jaoow.investmentapp.application.exception.EmailAlreadyInUseException;
import dev.jaoow.investmentapp.domain.entity.user.EmailChallengePurpose;
import dev.jaoow.investmentapp.domain.entity.user.EmailVerification;
import dev.jaoow.investmentapp.domain.entity.user.EmailVerificationChallenge;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.repository.user.EmailVerificationChallengeRepository;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import dev.jaoow.investmentapp.domain.repository.user.AuthSessionRepository;
import dev.jaoow.investmentapp.domain.repository.user.PasswordResetChallengeRepository;
import org.springframework.security.authentication.BadCredentialsException;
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
public class EmailVerificationService {
    private final UserRepository userRepository;
    private final EmailVerificationChallengeRepository challengeRepository;
    private final VerificationEmailSender emailSender;
    private final AuthSessionRepository sessions;
    private final PasswordResetChallengeRepository resetChallenges;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public EmailVerificationService(UserRepository userRepository, EmailVerificationChallengeRepository challengeRepository,
                                    VerificationEmailSender emailSender, AuthSessionRepository sessions,
                                    PasswordResetChallengeRepository resetChallenges, PasswordEncoder passwordEncoder, Clock clock) {
        this.userRepository = userRepository;
        this.challengeRepository = challengeRepository;
        this.emailSender = emailSender;
        this.sessions = sessions;
        this.resetChallenges = resetChallenges;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional
    public void request(String email) {
        User user = userRepository.findByEmailForUpdate(email).orElseThrow(InvalidVerificationTokenException::new);
        issue(user, user.getEmail(), EmailChallengePurpose.VERIFY);
    }

    @Transactional
    public void requestChange(String email, String password, String newEmail) {
        User user = userRepository.findByEmailForUpdate(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials.");
        }
        if (userRepository.existsByEmail(newEmail)) {
            throw new EmailAlreadyInUseException("Email already in use");
        }
        issue(user, newEmail, EmailChallengePurpose.CHANGE);
    }

    private void issue(User user, String targetEmail, EmailChallengePurpose purpose) {
        challengeRepository.deleteForUser(user.getId());
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        EmailVerificationChallenge challenge = new EmailVerificationChallenge();
        challenge.setId(UUID.randomUUID());
        challenge.setUser(user);
        challenge.setEmail(targetEmail);
        challenge.setPurpose(purpose);
        challenge.setTokenHash(hash(token));
        challenge.setExpiresAt(clock.instant().plus(Duration.ofHours(1)));
        challengeRepository.save(challenge);
        emailSender.send(targetEmail, token);
    }

    @Transactional
    public void confirm(String token) {
        String tokenHash = hash(token);
        Long userId = challengeRepository.findUserIdByTokenHash(tokenHash).orElseThrow(InvalidVerificationTokenException::new);
        User user = userRepository.findByIdForUpdate(userId).orElseThrow(InvalidVerificationTokenException::new);
        EmailVerificationChallenge challenge = challengeRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(InvalidVerificationTokenException::new);
        if (challenge.getConsumedAt() != null || !challenge.getExpiresAt().isAfter(clock.instant())) {
            throw new InvalidVerificationTokenException();
        }
        if (challenge.getPurpose() == EmailChallengePurpose.VERIFY && !challenge.getEmail().equals(user.getEmail())) {
            throw new InvalidVerificationTokenException();
        }
        if (challenge.getPurpose() == EmailChallengePurpose.CHANGE) {
            if (userRepository.existsByEmail(challenge.getEmail())) {
                throw new EmailAlreadyInUseException("Email already in use");
            }
            user.setEmail(challenge.getEmail());
            resetChallenges.deleteForUser(user.getId());
            sessions.revokeAllForUser(user.getId(), clock.instant());
        }
        challenge.setConsumedAt(clock.instant());
        user.setEmailVerification(EmailVerification.VERIFIED);
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }
}