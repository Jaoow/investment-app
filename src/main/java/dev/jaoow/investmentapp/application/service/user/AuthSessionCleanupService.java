package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.domain.repository.user.AuthSessionRepository;
import dev.jaoow.investmentapp.domain.repository.user.EmailVerificationChallengeRepository;
import dev.jaoow.investmentapp.domain.repository.user.PasswordResetChallengeRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class AuthSessionCleanupService {
    private final AuthSessionRepository authSessionRepository;
    private final EmailVerificationChallengeRepository challengeRepository;
    private final PasswordResetChallengeRepository resetChallengeRepository;

    public AuthSessionCleanupService(AuthSessionRepository authSessionRepository, EmailVerificationChallengeRepository challengeRepository,
                                     PasswordResetChallengeRepository resetChallengeRepository) {
        this.authSessionRepository = authSessionRepository;
        this.challengeRepository = challengeRepository;
        this.resetChallengeRepository = resetChallengeRepository;
    }

    @Scheduled(fixedDelayString = "${security.auth-session.cleanup-interval:3600000}")
    @Transactional
    public void deleteInactiveSessions() {
        authSessionRepository.deleteInactiveSessions(Instant.now());
        challengeRepository.deleteInactive(Instant.now());
        resetChallengeRepository.deleteInactive(Instant.now());
    }
}
