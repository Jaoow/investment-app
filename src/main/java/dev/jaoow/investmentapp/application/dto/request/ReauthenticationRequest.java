package dev.jaoow.investmentapp.application.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReauthenticationRequest(@NotBlank @Size(max = 128) String password) {
}