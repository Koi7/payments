package com.example.banking.api.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.example.banking.service.ContactNotFoundException;
import com.example.banking.service.EmailAlreadyInUseException;
import com.example.banking.service.IdempotencyKeyReusedException;
import com.example.banking.service.InsufficientFundsException;
import com.example.banking.service.InvalidContactException;
import com.example.banking.service.InvalidCredentialsException;
import com.example.banking.service.InvalidSearchFilterException;
import com.example.banking.service.LastEmailRequiredException;
import com.example.banking.service.LastPhoneRequiredException;
import com.example.banking.service.PhoneAlreadyInUseException;
import com.example.banking.service.RecipientNotFoundException;
import com.example.banking.service.SelfTransferException;

import javax.persistence.EntityNotFoundException;
import javax.servlet.http.HttpServletRequest;
import javax.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> FieldError.builder()
                        .field(error.getField())
                        .message(error.getDefaultMessage())
                        .build())
                .collect(Collectors.toList());
        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                "Request validation failed", request, fieldErrors);
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiError> handleBindException(BindException ex, HttpServletRequest request) {
        List<FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> FieldError.builder()
                        .field(error.getField())
                        .message(error.getDefaultMessage())
                        .build())
                .collect(Collectors.toList());
        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                "Request validation failed", request, fieldErrors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<FieldError> fieldErrors = ex.getConstraintViolations().stream()
                .map(violation -> FieldError.builder()
                        .field(leafField(violation.getPropertyPath().toString()))
                        .message(violation.getMessage())
                        .build())
                .collect(Collectors.toList());
        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                "Request validation failed", request, fieldErrors);
    }

    private static String leafField(String propertyPath) {
        int lastDot = propertyPath.lastIndexOf('.');
        return lastDot < 0 ? propertyPath : propertyPath.substring(lastDot + 1);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ApiError> handleBadRequest(Exception ex, HttpServletRequest request) {
        String field = null;
        String message = "Malformed or invalid request";
        if (ex instanceof MissingServletRequestParameterException) {
            field = ((MissingServletRequestParameterException) ex).getParameterName();
            message = "Required parameter is missing";
        } else if (ex instanceof MethodArgumentTypeMismatchException) {
            field = ((MethodArgumentTypeMismatchException) ex).getName();
            message = "Invalid parameter value";
        }
        List<FieldError> fieldErrors = field == null
                ? null
                : List.of(FieldError.builder().field(field).message(message).build());
        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                message, request, fieldErrors);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED,
                "HTTP method not allowed", request, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "Access denied", request, null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(
            AuthenticationException ex, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED,
                "Authentication required", request, null);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiError> handleInvalidCredentials(
            InvalidCredentialsException ex, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_CREDENTIALS,
                "Invalid credentials", request, null);
    }

    @ExceptionHandler(InvalidSearchFilterException.class)
    public ResponseEntity<ApiError> handleInvalidSearchFilter(
            InvalidSearchFilterException ex, HttpServletRequest request) {
        List<FieldError> fieldErrors = List.of(FieldError.builder()
                .field(ex.getField())
                .message(ex.getMessage())
                .build());
        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                "Request validation failed", request, fieldErrors);
    }

    @ExceptionHandler(InvalidContactException.class)
    public ResponseEntity<ApiError> handleInvalidContact(
            InvalidContactException ex, HttpServletRequest request) {
        List<FieldError> fieldErrors = List.of(FieldError.builder()
                .field(ex.getField())
                .message(ex.getMessage())
                .build());
        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                "Request validation failed", request, fieldErrors);
    }

    @ExceptionHandler(EmailAlreadyInUseException.class)
    public ResponseEntity<ApiError> handleEmailAlreadyInUse(
            EmailAlreadyInUseException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ErrorCode.EMAIL_ALREADY_IN_USE,
                "Email is already in use", request, null);
    }

    @ExceptionHandler(PhoneAlreadyInUseException.class)
    public ResponseEntity<ApiError> handlePhoneAlreadyInUse(
            PhoneAlreadyInUseException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ErrorCode.PHONE_ALREADY_IN_USE,
                "Phone is already in use", request, null);
    }

    @ExceptionHandler(LastEmailRequiredException.class)
    public ResponseEntity<ApiError> handleLastEmailRequired(
            LastEmailRequiredException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ErrorCode.LAST_EMAIL_REQUIRED,
                "At least one email is required", request, null);
    }

    @ExceptionHandler(LastPhoneRequiredException.class)
    public ResponseEntity<ApiError> handleLastPhoneRequired(
            LastPhoneRequiredException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ErrorCode.LAST_PHONE_REQUIRED,
                "At least one phone is required", request, null);
    }

    @ExceptionHandler(ContactNotFoundException.class)
    public ResponseEntity<ApiError> handleContactNotFound(
            ContactNotFoundException ex, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, ErrorCode.CONTACT_NOT_FOUND,
                "Contact not found", request, null);
    }

    @ExceptionHandler(SelfTransferException.class)
    public ResponseEntity<ApiError> handleSelfTransfer(
            SelfTransferException ex, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, ErrorCode.SELF_TRANSFER,
                "Cannot transfer to yourself", request, null);
    }

    @ExceptionHandler(RecipientNotFoundException.class)
    public ResponseEntity<ApiError> handleRecipientNotFound(
            RecipientNotFoundException ex, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, ErrorCode.RECIPIENT_NOT_FOUND,
                "Recipient not found", request, null);
    }

    @ExceptionHandler(InsufficientFundsException.class)
    public ResponseEntity<ApiError> handleInsufficientFunds(
            InsufficientFundsException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ErrorCode.INSUFFICIENT_FUNDS,
                "Insufficient funds for this transfer", request, null);
    }

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    public ResponseEntity<ApiError> handleIdempotencyKeyReused(
            IdempotencyKeyReusedException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ErrorCode.IDEMPOTENCY_KEY_REUSED,
                "Idempotency key was already used with a different request", request, null);
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ApiError> handleEntityNotFound(
            EntityNotFoundException ex, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Resource not found", request, null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(
            DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Нарушение целостности данных [traceId={}]", traceId());
        return error(HttpStatus.CONFLICT, ErrorCode.CONFLICT,
                "Request conflicts with existing data", request, null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(
            IllegalArgumentException ex, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                "Invalid request", request, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Необработанное исключение [traceId={}]", traceId(), ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                "Unexpected server error", request, null);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, ErrorCode code, String message,
                                           HttpServletRequest request, List<FieldError> fieldErrors) {
        ApiError body = ApiError.builder()
                .timestamp(Instant.now())
                .status(status.value())
                .code(code.name())
                .message(message)
                .path(request.getRequestURI())
                .traceId(traceId())
                .fieldErrors(fieldErrors == null || fieldErrors.isEmpty() ? null : fieldErrors)
                .build();
        return ResponseEntity.status(status).body(body);
    }

    private static String traceId() {
        String traceId = MDC.get("traceId");
        return traceId == null || traceId.isBlank() ? "unknown" : traceId;
    }
}
