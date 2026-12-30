package dev.jaoow.investmentapp.infrastructure.security;

import dev.jaoow.investmentapp.application.service.user.ExternalIdentityGateway;
import dev.jaoow.investmentapp.application.service.user.ExternalIdentity;
import dev.jaoow.investmentapp.application.exception.ExternalProviderUnavailableException;
import dev.jaoow.investmentapp.domain.entity.user.ExternalProvider;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class UnavailableExternalIdentityGateway implements ExternalIdentityGateway {
    @Override
    public Set<ExternalProvider> availableProviders() {
        return Set.of();
    }

    @Override
    public ExternalIdentity verify(ExternalProvider provider, String code, String state) {
        throw new ExternalProviderUnavailableException();
    }
}