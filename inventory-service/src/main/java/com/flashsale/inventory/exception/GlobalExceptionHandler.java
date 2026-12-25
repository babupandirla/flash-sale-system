package com.flashsale.inventory.exception;

import io.micrometer.tracing.Tracer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final Tracer tracer;

    // 1. Invalid Arguments (e.g., negative stock quantity) -> 400 Bad Request
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Invalid argument: {}", ex.getMessage());
        return buildProblem(HttpStatus.BAD_REQUEST, "Invalid Request Argument",
                ex.getMessage());
    }

    // 2. Missing Query Parameters (e.g., missing ?quantity=10 on /seed) -> 400 Bad Request
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ProblemDetail handleMissingParam(MissingServletRequestParameterException ex) {
        return buildProblem(HttpStatus.BAD_REQUEST, "Missing Query Parameter",
                ex.getMessage());
    }

    // 3. Parameter Type Mismatch (e.g., ?quantity=abc) -> 400 Bad Request
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String detail = String.format("Parameter '%s' must be of type %s",
                ex.getName(),
                ex.getRequiredType() != null ? ex.getRequiredType()
                        .getSimpleName() : "expected");
        return buildProblem(HttpStatus.BAD_REQUEST, "Parameter Type Mismatch",
                detail);
    }

    // 4. Stock / Reservation Conflicts -> 409 Conflict
    @ExceptionHandler({IllegalStateException.class, OptimisticLockingFailureException.class})
    public ProblemDetail handleConflict(RuntimeException ex) {
        log.warn("Inventory conflict: {}", ex.getMessage());
        return buildProblem(HttpStatus.CONFLICT, "Inventory State Conflict",
                ex.getMessage());
    }

    // 5. Catch-All Unexpected Server Errors -> 500 Internal Server Error
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGeneric(Exception ex) {
        log.error("Unhandled exception in inventory-service", ex);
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
