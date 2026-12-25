package com.dotran.oms.customer.infrastructure.rest.exception;

import com.dotran.oms.core.exception.BusinessException;
import com.dotran.oms.core.rest.ErrorResponse;
import com.dotran.oms.core.rest.GlobalExceptionHandler;
import com.dotran.oms.customer.application.exception.ProfileChangedException;
import com.dotran.oms.customer.application.exception.ProfileNotFoundException;
import com.dotran.oms.customer.application.exception.SignedInUserChangedException;
import com.dotran.oms.customer.infrastructure.persistence.DatabaseFailures;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;

import java.time.Instant;
import java.util.List;

/**
 * oms-core's handler with this service's errors, and logs that never carry an exception message: one can quote a name or a
 * phone (ADR 0010). It replaces oms-core's own bean, which the component scan leaves out (CustomerServiceApplication).
 * Every answer is an {@link ErrorResponse} with a fixed text; a refusal (4xx) is one line without a stack
 * trace: INFO, but WARN for a 403, a token whose user is not a UUID (the identity provider is set up wrongly).
 * Framework errors (404 for an unknown path, 405, 406 ...) have the status name as code.
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class CustomerExceptionHandler extends GlobalExceptionHandler {

    static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    static final String CUSTOMER_BUSY = "CUSTOMER_BUSY";
    static final String CONFLICT = "customer.profile.conflict";

    /** Empty in the web slices. */
    private final ObjectProvider<MeterRegistry> registries;

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ErrorResponse> invalid(InvalidRequestException ex, HttpServletRequest request) {
        return refused(HttpStatus.BAD_REQUEST, VALIDATION_FAILED, "Validation failed", ex.getErrors(),
                request.getRequestURI());
    }

    @ExceptionHandler(ProfileNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(ProfileNotFoundException ex, HttpServletRequest request) {
        return refused(HttpStatus.NOT_FOUND, ex.getCode(), ex.getMessage(), null, request.getRequestURI());
    }

    @ExceptionHandler({ProfileChangedException.class, SignedInUserChangedException.class})
    public ResponseEntity<ErrorResponse> conflict(BusinessException ex, HttpServletRequest request) {
        registries.ifAvailable(registry -> Counter.builder(CONFLICT).tag("reason", ex.getCode())
                .description("Saves and deletes refused because the profile or the signed-in user changed")
                .register(registry).increment());
        return refused(HttpStatus.CONFLICT, ex.getCode(), ex.getMessage(), null, request.getRequestURI());
    }

    /** Busy or not reachable: 503, and repeating the call is safe. Anything else is a fault: 500. */
    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    public ResponseEntity<ErrorResponse> database(RuntimeException ex, HttpServletRequest request) {
        if (!DatabaseFailures.isBusy(ex)) {
            return ResponseEntity.internalServerError().body(handleUnexpected(ex, request));
        }
        log.warn("Database busy", Redacted.of(ex));
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header(HttpHeaders.RETRY_AFTER, "1")
                .body(error(HttpStatus.SERVICE_UNAVAILABLE, CUSTOMER_BUSY, "The service is busy, try again", null,
                        request.getRequestURI()));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(@NonNull HttpMessageNotReadableException ex,
                                                                  @NonNull HttpHeaders headers,
                                                                  @NonNull HttpStatusCode status,
                                                                  @NonNull WebRequest request) {
        log.info("Refused: {}", VALIDATION_FAILED);
        return ResponseEntity.badRequest().body(error(HttpStatus.BAD_REQUEST, VALIDATION_FAILED, "Validation failed",
                List.of("The body must be a JSON object with the texts name, phone and revision"), path(request)));
    }

    /** Spring's own errors; their headers (e.g. Allow) are kept. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(@NonNull Exception ex, @Nullable Object body,
                                                             @NonNull HttpHeaders headers,
                                                             @NonNull HttpStatusCode statusCode,
                                                             @NonNull WebRequest request) {
        HttpStatus resolved = HttpStatus.resolve(statusCode.value());
        HttpStatus status = resolved == null ? HttpStatus.INTERNAL_SERVER_ERROR : resolved;
        if (status.is5xxServerError()) {
            logError(ex);
        } else {
            log.info("Refused: {}", status.name());
        }
        return new ResponseEntity<>(error(status, status.name(), status.getReasonPhrase(), null, path(request)), headers,
                status);
    }

    /** 401 and 403 from oms-core's exceptions: the class only. */
    @Override
    protected void logDenied(Exception ex) {
        log.warn("Denied: {}", ex.getClass().getSimpleName());
    }

    @Override
    protected void logError(Exception ex) {
        log.error("Unexpected failure", Redacted.of(ex));
    }

    private static ResponseEntity<ErrorResponse> refused(HttpStatus status, String code, String message,
                                                         List<String> errors, String path) {
        log.info("Refused: {}", code);
        return ResponseEntity.status(status).body(error(status, code, message, errors, path));
    }

    private static String path(WebRequest request) {
        return request instanceof ServletWebRequest servlet ? servlet.getRequest().getRequestURI() : null;
    }

    private static ErrorResponse error(HttpStatus status, String code, String message, List<String> errors, String path) {
        return ErrorResponse.builder().timestamp(Instant.now()).status(status.value()).error(message).errors(errors)
                .code(code).path(path).build();
    }
}
