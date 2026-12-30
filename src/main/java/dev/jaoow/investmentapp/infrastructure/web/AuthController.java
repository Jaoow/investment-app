package dev.jaoow.investmentapp.infrastructure.web;

import dev.jaoow.investmentapp.application.dto.request.RefreshTokenRequest;
import dev.jaoow.investmentapp.application.dto.request.ReauthenticationRequest;
import dev.jaoow.investmentapp.application.dto.request.PasswordResetRequest;
import dev.jaoow.investmentapp.application.dto.request.PasswordResetConfirmRequest;
import dev.jaoow.investmentapp.application.dto.request.ChangePasswordRequest;
import dev.jaoow.investmentapp.application.dto.request.ChangeEmailRequest;
import dev.jaoow.investmentapp.application.dto.request.ExternalLinkRequest;
import dev.jaoow.investmentapp.application.dto.request.ExternalProofRequest;
import dev.jaoow.investmentapp.application.dto.request.UpdateProfileRequest;
import dev.jaoow.investmentapp.application.dto.request.UserLoginRequest;
import dev.jaoow.investmentapp.application.dto.request.UserRegisterRequest;
import dev.jaoow.investmentapp.application.dto.request.VerificationTokenRequest;
import dev.jaoow.investmentapp.application.dto.response.UserLoginResponse;
import dev.jaoow.investmentapp.application.dto.response.AuthSessionResponse;
import dev.jaoow.investmentapp.application.dto.response.ExternalProviderResponse;
import dev.jaoow.investmentapp.application.dto.response.UserResponse;
import dev.jaoow.investmentapp.application.service.user.AuthService;
import dev.jaoow.investmentapp.application.service.user.EmailVerificationService;
import dev.jaoow.investmentapp.application.service.user.ExternalIdentityGateway;
import dev.jaoow.investmentapp.application.service.user.PasswordResetService;
import dev.jaoow.investmentapp.application.service.user.ExternalIdentityService;
import dev.jaoow.investmentapp.application.service.user.UserService;
import dev.jaoow.investmentapp.domain.entity.user.ExternalProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;
import java.util.Arrays;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final UserService userService;
    private final AuthService authService;
    private final EmailVerificationService emailVerificationService;
    private final ExternalIdentityGateway externalIdentityGateway;
    private final PasswordResetService passwordResetService;
    private final ExternalIdentityService externalIdentityService;

    public AuthController(UserService userService, AuthService authService, EmailVerificationService emailVerificationService,
                          ExternalIdentityGateway externalIdentityGateway, PasswordResetService passwordResetService,
                          ExternalIdentityService externalIdentityService) {
        this.userService = userService;
        this.authService = authService;
        this.emailVerificationService = emailVerificationService;
        this.externalIdentityGateway = externalIdentityGateway;
        this.passwordResetService = passwordResetService;
        this.externalIdentityService = externalIdentityService;
    }

    @PostMapping("/login")
    public UserLoginResponse login(@Valid @RequestBody UserLoginRequest userLoginRequest) {
        return authService.login(userLoginRequest);
    }

    @PostMapping("/refresh")
    public UserLoginResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return authService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
    }

    @GetMapping("/me")
    public UserResponse me(Principal principal) {
        return userService.self(principal);
    }

    @PutMapping("/me")
    public UserResponse updateProfile(Principal principal, @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(principal, request.name());
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(Principal principal, @Valid @RequestBody ReauthenticationRequest request) {
        authService.deleteAccount(principal.getName(), request.password());
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(Principal principal, @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(principal.getName(), request.currentPassword(), request.newPassword());
    }

    @GetMapping("/sessions")
    public List<AuthSessionResponse> sessions(Principal principal,
                                              @RequestHeader(value = "Authorization", required = false) String authorization) {
        String accessToken = authorization != null && authorization.startsWith("Bearer ") ? authorization.substring(7) : null;
        return authService.listSessions(principal.getName(), accessToken);
    }

    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeSession(Principal principal, @PathVariable UUID sessionId,
                              @Valid @RequestBody ReauthenticationRequest request) {
        authService.revokeSession(principal.getName(), sessionId, request.password());
    }

    @PostMapping("/email-verification/request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestEmailVerification(Principal principal) {
        emailVerificationService.request(principal.getName());
    }

    @PutMapping("/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestEmailChange(Principal principal, @Valid @RequestBody ChangeEmailRequest request) {
        emailVerificationService.requestChange(principal.getName(), request.password(), request.newEmail());
    }

    @PostMapping("/email-verification/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmEmailVerification(@Valid @RequestBody VerificationTokenRequest request) {
        emailVerificationService.confirm(request.token());
    }

    @PostMapping("/password-reset/request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.request(request.email());
    }

    @PostMapping("/password-reset/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResetService.confirm(request.token(), request.newPassword());
    }

    @GetMapping("/providers")
    public List<ExternalProviderResponse> providers() {
        var available = externalIdentityGateway.availableProviders();
        return Arrays.stream(ExternalProvider.values())
                .map(provider -> new ExternalProviderResponse(provider, available.contains(provider))).toList();
    }

    @GetMapping("/external")
    public List<ExternalProviderResponse> linkedProviders(Principal principal) {
        return externalIdentityService.list(principal.getName()).stream()
                .map(provider -> new ExternalProviderResponse(provider, externalIdentityGateway.availableProviders().contains(provider))).toList();
    }

    @PostMapping("/external/{provider}/login")
    public UserLoginResponse externalLogin(@PathVariable ExternalProvider provider, @Valid @RequestBody ExternalProofRequest request) {
        return externalIdentityService.login(provider, request.code(), request.state());
    }

    @PostMapping("/external/{provider}/link")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void linkExternal(Principal principal, @PathVariable ExternalProvider provider, @Valid @RequestBody ExternalLinkRequest request) {
        externalIdentityService.link(principal.getName(), provider, request.code(), request.state(), request.password());
    }

    @DeleteMapping("/external/{provider}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlinkExternal(Principal principal, @PathVariable ExternalProvider provider, @Valid @RequestBody ReauthenticationRequest request) {
        externalIdentityService.unlink(principal.getName(), provider, request.password());
    }

    @PostMapping("/register")
    public UserResponse register(@Valid @RequestBody UserRegisterRequest userRegisterRequest) {
        return userService.register(userRegisterRequest);
    }

    @PostMapping("/assign-role")
    public void assignRole(@RequestParam String email, @RequestParam String role) {
        userService.assignRoleToUser(email, role);
    }
}
