package com.flashsale.order.exception;

import io.micrometer.tracing.Tracer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final Tracer tracer;

    // 1. Out of Stock / Business Rule Conflicts -> 409 Conflict
    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleConflict(IllegalStateException ex) {
        log.warn("Business conflict: {}", ex.getMessage());
        return buildProblem(HttpStatus.CONFLICT, "Business Rule Conflict",
                ex.getMessage());
    }

    // 2. Bean Validation Failures (@Valid) -> 400 Bad Request with field-level map
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        err -> err.getDefaultMessage() !=
                                null ? err.getDefaultMessage() : "Invalid value",
                        (a, b) -> a
                ));
        ProblemDetail problem = buildProblem(
                HttpStatus.BAD_REQUEST,
                "Validation Failed",
                "One or more request fields are invalid"
        );
        problem.setProperty("errors", fieldErrors);
        return problem;
    }

    // 3. Missing Required Headers (e.g., X-Idempotency-Key) -> 400 Bad Request
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException ex) {
        return buildProblem(HttpStatus.BAD_REQUEST, "Missing Required Header",
                ex.getMessage());
    }

    // 4. Malformed JSON Payload -> 400 Bad Request
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleMalformedJson(HttpMessageNotReadableException ex) {
        return buildProblem(HttpStatus.BAD_REQUEST, "Malformed JSON Request",
                "Unable to parse request body");
    }

    // 5. Optimistic Locking Collision (@Version) -> 409 Conflict
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
        log.warn("Concurrent modification detected: {}", ex.getMessage());
        return buildProblem(
                HttpStatus.CONFLICT,
                "Concurrent Update Conflict",
                "Resource was modified by another concurrent request, please retry"
        );
    }

    // 6. Catch-All Unexpected Server Errors -> 500 Internal Server Error
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGeneric(Exception ex) {
        log.error("Unhandled exception in order-service", ex);
        return buildProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal Server Error",
                "An unexpected error occurred. Please contact support with the traceId."
        );
    }

    private ProblemDetail buildProblem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status,
                detail);
        problem.setTitle(title);
        problem.setProperty("timestamp", Instant.now());
        if (tracer.currentSpan() != null) {
            problem.setProperty("traceId", tracer.currentSpan()
                    .context()
                    .traceId());
        }
        return problem;
    }
}
