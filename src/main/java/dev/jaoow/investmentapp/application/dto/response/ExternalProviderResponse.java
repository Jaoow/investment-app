package dev.jaoow.investmentapp.application.dto.response;

import dev.jaoow.investmentapp.domain.entity.user.ExternalProvider;

public record ExternalProviderResponse(ExternalProvider provider, boolean available) {
}