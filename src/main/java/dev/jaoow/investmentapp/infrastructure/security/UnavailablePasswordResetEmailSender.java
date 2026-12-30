package dev.jaoow.investmentapp.infrastructure.security;

import dev.jaoow.investmentapp.application.exception.VerificationDeliveryUnavailableException;
import dev.jaoow.investmentapp.application.service.user.PasswordResetEmailSender;
import org.springframework.stereotype.Component;

@Component
public class UnavailablePasswordResetEmailSender implements PasswordResetEmailSender {
    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public void send(String email, String token) {
        throw new VerificationDeliveryUnavailableException();
    }
}