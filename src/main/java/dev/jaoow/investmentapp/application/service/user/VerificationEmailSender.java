package dev.jaoow.investmentapp.application.service.user;

public interface VerificationEmailSender {
    void send(String email, String token);
}