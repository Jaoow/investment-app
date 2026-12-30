package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.domain.entity.user.ExternalProvider;

import java.util.Set;

public interface ExternalIdentityGateway {
    Set<ExternalProvider> availableProviders();
    ExternalIdentity verify(ExternalProvider provider, String code, String state);
}