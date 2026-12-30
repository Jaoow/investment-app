package dev.jaoow.investmentapp.infrastructure.security;

import dev.jaoow.investmentapp.application.service.user.UserService;
import dev.jaoow.investmentapp.domain.repository.user.AuthSessionRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

@Component
public class JwtRequestFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final HandlerExceptionResolver handlerExceptionResolver;
    private final UserService userService;
    private final AuthSessionRepository authSessionRepository;

    public JwtRequestFilter(JwtService jwtService, HandlerExceptionResolver handlerExceptionResolver, UserService userService,
                            AuthSessionRepository authSessionRepository) {
        this.jwtService = jwtService;
        this.handlerExceptionResolver = handlerExceptionResolver;
        this.userService = userService;
        this.authSessionRepository = authSessionRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        try {
            String jwt = extractJwtFromRequest(request);
            if (jwt != null) {
                String userEmail = jwtService.extractUsername(jwt);
                if (userEmail != null && isAuthenticationAbsent()) {
                    processAuthentication(request, jwt, userEmail);
                }
            }

            filterChain.doFilter(request, response);
        } catch (Exception e) {
            handlerExceptionResolver.resolveException(request, response, null, e);
        }
    }

    private void processAuthentication(HttpServletRequest request, String jwt, String userEmail) {
        UserDetails userDetails;
        try {
            userDetails = userService.loadUserByUsername(userEmail);
        } catch (UsernameNotFoundException ex) {
            return;
        }
        UUID sessionId = jwtService.extractSessionId(jwt);

        if (sessionId != null
                && jwtService.isTokenValid(jwt, userDetails)
                && authSessionRepository.existsByIdAndRevokedAtIsNullAndExpiresAtAfter(sessionId, Instant.now())) {
            UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities()
            );
            authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authToken);
        }
    }

    private boolean isAuthenticationAbsent() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null;
    }

    private String extractJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
