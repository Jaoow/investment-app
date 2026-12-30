package dev.jaoow.investmentapp.application.service.user;

import dev.jaoow.investmentapp.application.dto.response.UserLoginResponse;
import dev.jaoow.investmentapp.application.exception.ExternalIdentityConflictException;
import dev.jaoow.investmentapp.application.exception.ExternalProviderUnavailableException;
import dev.jaoow.investmentapp.application.exception.ResourceNotFoundException;
import dev.jaoow.investmentapp.domain.entity.user.ExternalIdentityLink;
import dev.jaoow.investmentapp.domain.entity.user.ExternalProvider;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.repository.user.AuthSessionRepository;
import dev.jaoow.investmentapp.domain.repository.user.ExternalIdentityRepository;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

@Service
public class ExternalIdentityService {
    private final ExternalIdentityGateway gateway;
    private final ExternalIdentityRepository links;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final AuthSessionRepository sessions;
    private final Clock clock;

    public ExternalIdentityService(ExternalIdentityGateway gateway, ExternalIdentityRepository links, UserRepository users,
                                   PasswordEncoder passwordEncoder, AuthService authService, AuthSessionRepository sessions, Clock clock) {
        this.gateway = gateway;
        this.links = links;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.sessions = sessions;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ExternalProvider> list(String email) {
        return links.findAllByUserEmail(email).stream().map(ExternalIdentityLink::getProvider).toList();
    }

    @Transactional
    public void link(String email, ExternalProvider provider, String code, String state, String password) {
        User user = reauthenticate(email, password);
        ExternalIdentity identity = verify(provider, code, state);
        if (links.findByUserIdAndProvider(user.getId(), provider).isPresent()
                || links.findByProviderAndIssuerAndSubject(provider, identity.issuer(), identity.subject()).isPresent()) {
            throw new ExternalIdentityConflictException();
        }
        ExternalIdentityLink link = new ExternalIdentityLink();
        link.setId(UUID.randomUUID());
        link.setUser(user);
        link.setProvider(provider);
        link.setIssuer(identity.issuer());
        link.setSubject(identity.subject());
        links.save(link);
    }

    @Transactional
    public UserLoginResponse login(ExternalProvider provider, String code, String state) {
        ExternalIdentity identity = verify(provider, code, state);
        ExternalIdentityLink link = links.findByProviderAndIssuerAndSubject(provider, identity.issuer(), identity.subject())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        User user = users.findByIdForUpdate(link.getUser().getId())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        links.findByProviderAndIssuerAndSubject(provider, identity.issuer(), identity.subject())
            .filter(current -> current.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        return authService.createSession(user);
    }

    @Transactional
    public void unlink(String email, ExternalProvider provider, String password) {
        User user = reauthenticate(email, password);
        ExternalIdentityLink link = links.findByUserIdAndProvider(user.getId(), provider)
                .orElseThrow(() -> new ResourceNotFoundException("External identity not found."));
        links.delete(link);
        sessions.revokeAllForUser(user.getId(), clock.instant());
    }

    private User reauthenticate(String email, String password) {
        User user = users.findByEmailForUpdate(email).orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials.");
        }
        return user;
    }

    private ExternalIdentity verify(ExternalProvider provider, String code, String state) {
        if (!gateway.availableProviders().contains(provider)) {
            throw new ExternalProviderUnavailableException();
        }
        ExternalIdentity identity = gateway.verify(provider, code, state);
        if (identity == null || identity.provider() != provider || identity.issuer() == null || identity.issuer().isBlank()
                || identity.issuer().length() > 512 || identity.subject() == null || identity.subject().isBlank()
                || identity.subject().length() > 255) {
            throw new BadCredentialsException("Invalid credentials.");
        }
        return identity;
    }
}