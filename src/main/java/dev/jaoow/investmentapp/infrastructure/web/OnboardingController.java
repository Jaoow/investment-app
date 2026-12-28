package dev.jaoow.investmentapp.infrastructure.web;

import dev.jaoow.investmentapp.application.service.user.OnboardingService;
import dev.jaoow.investmentapp.application.service.user.OnboardingService.State;
import dev.jaoow.investmentapp.application.service.user.OnboardingService.Step;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/auth/onboarding")
public class OnboardingController {
    private final OnboardingService onboarding;

    public OnboardingController(OnboardingService onboarding) {
        this.onboarding = onboarding;
    }

    public record VisibilityRequest(@NotNull Boolean dismissed) {}

    @GetMapping
    public State get(Principal principal) {
        return onboarding.get(principal);
    }

    @PutMapping("/steps/{step}")
    public State complete(Principal principal, @PathVariable Step step) {
        return onboarding.complete(principal, step);
    }

    @PutMapping("/visibility")
    public State setVisibility(Principal principal, @Valid @RequestBody VisibilityRequest request) {
        return onboarding.setDismissed(principal, request.dismissed());
    }
}
