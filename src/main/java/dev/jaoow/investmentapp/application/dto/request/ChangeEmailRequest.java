package dev.jaoow.investmentapp.application.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeEmailRequest(@NotBlank @Size(max = 128) String password,
                                 @NotBlank @Email @Size(max = 254) String newEmail) {
}