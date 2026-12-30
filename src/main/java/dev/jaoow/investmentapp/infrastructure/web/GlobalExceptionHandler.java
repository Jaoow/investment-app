package dev.jaoow.investmentapp.infrastructure.web;

import dev.jaoow.investmentapp.application.exception.*;
import io.jsonwebtoken.JwtException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ExternalProviderUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleExternalProviderUnavailable(ExternalProviderUnavailableException ex) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "EXTERNAL_PROVIDER_UNAVAILABLE", "External provider is unavailable.", null);
    }

    @ExceptionHandler(ExternalIdentityConflictException.class)
    public ResponseEntity<ErrorResponse> handleExternalIdentityConflict(ExternalIdentityConflictException ex) {
        return error(HttpStatus.CONFLICT, "EXTERNAL_IDENTITY_CONFLICT", "External identity cannot be linked.", null);
    }

    @ExceptionHandler(EmailAlreadyInUseException.class)
    public ResponseEntity<ErrorResponse> handleEmailAlreadyInUse(EmailAlreadyInUseException ex) {
        return error(HttpStatus.CONFLICT, "EMAIL_ALREADY_IN_USE", "Email already in use.", null);
    }

    @ExceptionHandler(InvalidVerificationTokenException.class)
    public ResponseEntity<ErrorResponse> handleInvalidVerificationToken(InvalidVerificationTokenException ex) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_TOKEN", "Invalid or expired verification token.", null);
    }

    @ExceptionHandler(InvalidPasswordResetTokenException.class)
    public ResponseEntity<ErrorResponse> handleInvalidPasswordResetToken(InvalidPasswordResetTokenException ex) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN", "Invalid or expired reset token.", null);
    }

    @ExceptionHandler(VerificationDeliveryUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleVerificationDeliveryUnavailable(VerificationDeliveryUnavailableException ex) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "VERIFICATION_UNAVAILABLE", "Email verification is unavailable.", null);
    }

    @ExceptionHandler(PositionConflictException.class)
    public ResponseEntity<ErrorResponse> handlePositionConflict(PositionConflictException ex) {
        return error(HttpStatus.CONFLICT, "POSITION_CONFLICT", ex.getMessage(), null);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleResourceNotFoundException(ResourceNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Resource not found.", ex.getMessage());
    }

    @ExceptionHandler(PortfolioNotFoundException.class)
    public ResponseEntity<ErrorResponse> handlePortfolioNotFoundException(PortfolioNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "PORTFOLIO_NOT_FOUND", "Portfolio not found.", ex.getMessage());
    }

    @ExceptionHandler(AssetMovementNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleAssetMovementNotFoundException(AssetMovementNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "ASSET_MOVEMENT_NOT_FOUND", "Asset movement not found.", ex.getMessage());
    }

    @ExceptionHandler(PortfolioMismatchException.class)
    public ResponseEntity<ErrorResponse> handlePortfolioMismatchException(PortfolioMismatchException ex) {
        return error(HttpStatus.BAD_REQUEST, "PORTFOLIO_MISMATCH", "Portfolio mismatch.", ex.getMessage());
    }

    @ExceptionHandler(AssetMovementImportException.class)
    public ResponseEntity<ErrorResponse> handleAssetMovementImportException(AssetMovementImportException ex) {
        return error(HttpStatus.BAD_REQUEST, "ASSET_MOVEMENT_IMPORT_FAILED", "Asset movement import failed.", ex.getMessage());
    }

    @ExceptionHandler(dev.jaoow.investmentapp.application.exception.B3ImportException.class)
    public ResponseEntity<ErrorResponse> handleB3ImportException(dev.jaoow.investmentapp.application.exception.B3ImportException ex) {
        return error(HttpStatus.BAD_REQUEST, "B3_IMPORT_FAILED", "B3 position import failed.", ex.getMessage());
    }

    @ExceptionHandler(TickerNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleTickerNotFoundException(TickerNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "TICKER_NOT_FOUND", "Ticker not found.", ex.getMessage());
    }

    @ExceptionHandler(InvalidTickerException.class)
    public ResponseEntity<ErrorResponse> handleInvalidTickerException(InvalidTickerException ex) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_TICKER", ex.getMessage(), null);
    }

    @ExceptionHandler(InvalidCurrencyException.class)
    public ResponseEntity<ErrorResponse> handleInvalidCurrencyException(InvalidCurrencyException ex) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_CURRENCY", ex.getMessage(), null);
    }

    @ExceptionHandler(InvalidAllocationException.class)
    public ResponseEntity<ErrorResponse> handleInvalidAllocationException(InvalidAllocationException ex) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_ALLOCATION", "Allocation is invalid.", ex.getMessage());
    }

    @ExceptionHandler(InvalidPortfolioPositionException.class)
    public ResponseEntity<ErrorResponse> handleInvalidPortfolioPositionException(InvalidPortfolioPositionException ex) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_PORTFOLIO_POSITION", ex.getMessage(), null);
    }

    @ExceptionHandler(InvalidPortfolioShareException.class)
    public ResponseEntity<ErrorResponse> handleInvalidPortfolioShareException(InvalidPortfolioShareException ex) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_PORTFOLIO_SHARE", "Portfolio share is invalid.", ex.getMessage());
    }

    @ExceptionHandler(PositionQuotesUnavailableException.class)
    public ResponseEntity<ErrorResponse> handlePositionQuotesUnavailable(PositionQuotesUnavailableException ex) {
        log.warn("Position quotes unavailable for {}", ex.getTickers());
        return error(HttpStatus.SERVICE_UNAVAILABLE, "MARKET_DATA_UNAVAILABLE", ex.getMessage(),
                Map.of("tickers", ex.getTickers()));
    }

    @ExceptionHandler(MarketDataUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleMarketDataUnavailableException(MarketDataUnavailableException ex) {
        log.error("Market data unavailable: {}", ex.getMessage(), ex);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "MARKET_DATA_UNAVAILABLE", "Market data is unavailable.", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();

        ex.getBindingResult().getAllErrors().forEach((error) -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed.", errors);
    }

    @ExceptionHandler(AuthorizationDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAuthorizationDeniedException(AuthorizationDeniedException ex) {
        return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied.", ex.getMessage());
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidationException(HandlerMethodValidationException ex) {
        if (ex.isForReturnValue()) {
            return handleGenericException(ex);
        }

        var violations = ex.getAllValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream())
                .map(MessageSourceResolvable::getDefaultMessage)
                .toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed.",
                Map.of("violations", violations));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleArgumentTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed.",
                Map.of("parameter", ex.getName()));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFoundException(NoResourceFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Resource not found.", Map.of("path", ex.getResourcePath()));
    }

    @ExceptionHandler(JwtException.class)
    public ResponseEntity<ErrorResponse> handleJwtException(JwtException ex) {
        String code = ex instanceof io.jsonwebtoken.ExpiredJwtException ? "TOKEN_EXPIRED" : "INVALID_TOKEN";
        String detail = ex instanceof io.jsonwebtoken.ExpiredJwtException ? "Token has expired." : "Invalid token.";
        return error(HttpStatus.UNAUTHORIZED, code, "Authentication failed.", detail);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentialsException(BadCredentialsException ex) {
        return error(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Invalid credentials.", ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(Exception ex) {
        log.error("An unexpected error occurred", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", "An unexpected error occurred.", null);
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String code, String message, Object detail) {
        Map<String, Object> details = new LinkedHashMap<>();
        if (detail instanceof Map<?, ?> values) {
            values.forEach((key, value) -> details.put(String.valueOf(key), value));
        } else if (detail != null) {
            details.put("reason", detail);
        }
        return ResponseEntity.status(status).body(new ErrorResponse(Instant.now(), status.value(), code, message, details));
    }
}
