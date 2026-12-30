package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.domain.entity.user.ExternalProvider;

public record ExternalIdentity(ExternalProvider provider, String issuer, String subject, String email, boolean emailVerified) {
}