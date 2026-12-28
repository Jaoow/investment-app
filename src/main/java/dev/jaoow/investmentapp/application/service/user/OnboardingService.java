package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.application.exception.ResourceNotFoundException;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.Principal;

@Service
public class OnboardingService {
    private final UserRepository users;

    public OnboardingService(UserRepository users) {
        this.users = users;
    }

    public enum Step {
        PORTFOLIO, INVESTMENTS, EXPLORE_PORTFOLIO, GOALS, CONTRIBUTIONS, SETTINGS
    }

    public record State(boolean dismissed, boolean portfolio, boolean investments, boolean explorePortfolio,
                        boolean goals, boolean contributions, boolean settings) {
        static State from(User user) {
            return new State(user.isOnboardingDismissed(), user.isOnboardingPortfolio(), user.isOnboardingInvestments(),
                    user.isOnboardingExplorePortfolio(), user.isOnboardingGoals(), user.isOnboardingContributions(),
                    user.isOnboardingSettings());
        }
    }

    @Transactional(readOnly = true)
    public State get(Principal principal) {
        return State.from(users.findByEmail(principal.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found")));
    }

    @Transactional
    public State complete(Principal principal, Step step) {
        User user = lockedUser(principal);
        switch (step) {
            case PORTFOLIO -> user.setOnboardingPortfolio(true);
            case INVESTMENTS -> user.setOnboardingInvestments(true);
            case EXPLORE_PORTFOLIO -> user.setOnboardingExplorePortfolio(true);
            case GOALS -> user.setOnboardingGoals(true);
            case CONTRIBUTIONS -> user.setOnboardingContributions(true);
            case SETTINGS -> user.setOnboardingSettings(true);
        }
        return State.from(user);
    }

    @Transactional
    public State setDismissed(Principal principal, boolean dismissed) {
        User user = lockedUser(principal);
        user.setOnboardingDismissed(dismissed);
        return State.from(user);
    }

    private User lockedUser(Principal principal) {
        return users.findByEmailForUpdate(principal.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
