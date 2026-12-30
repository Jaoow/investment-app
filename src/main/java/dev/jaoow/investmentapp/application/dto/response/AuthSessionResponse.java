package dev.jaoow.investmentapp.application.dto.response;

import java.time.Instant;
import java.util.UUID;

public record AuthSessionResponse(UUID id, Instant createdAt, Instant expiresAt, boolean current) {
}