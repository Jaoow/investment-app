package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.domain.repository.user.AuthSessionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class AuthSessionCleanupService {
    private final AuthSessionRepository authSessionRepository;

    public AuthSessionCleanupService(AuthSessionRepository authSessionRepository) {
        this.authSessionRepository = authSessionRepository;
    }

    @Scheduled(fixedDelayString = "${security.auth-session.cleanup-interval:3600000}")
    @Transactional
    public void deleteInactiveSessions() {
        authSessionRepository.deleteInactiveSessions(Instant.now());
    }
}
