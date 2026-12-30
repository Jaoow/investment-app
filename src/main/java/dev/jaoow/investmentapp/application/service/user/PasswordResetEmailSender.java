package dev.jaoow.investmentapp.application.service.user;

public interface PasswordResetEmailSender {
    boolean isAvailable();
    void send(String email, String token);
}