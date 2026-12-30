package dev.jaoow.investmentapp.application.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExternalLinkRequest(@NotBlank @Size(max = 4096) String code, @NotBlank @Size(max = 1024) String state,
                                  @NotBlank @Size(max = 128) String password) {
}