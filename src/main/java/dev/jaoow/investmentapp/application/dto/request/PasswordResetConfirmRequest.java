package dev.jaoow.investmentapp.application.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.nio.charset.StandardCharsets;

public record PasswordResetConfirmRequest(@NotBlank @Size(max = 128) String token,
                                          @NotBlank @Size(min = 8, max = 128) String newPassword) {
    @AssertTrue(message = "New password must not exceed 72 UTF-8 bytes")
    public boolean isNewPasswordWithinBcryptLimit() {
        return newPassword == null || newPassword.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}