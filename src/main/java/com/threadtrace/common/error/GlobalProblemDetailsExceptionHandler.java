package com.threadtrace.common.error;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Requirement C3: Standardized RFC 9457 Problem Details error responses across all endpoints.
 */
@RestControllerAdvice
public class GlobalProblemDetailsExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Resource Not Found");
        problem.setType(URI.create("https://threadtrace.com/problems/resource-not-found"));
        enrichProblem(problem, request);
        return problem;
    }

    @ExceptionHandler(DomainRuleViolationException.class)
    public ProblemDetail handleDomainViolation(DomainRuleViolationException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle("Supply-Chain Domain Rule Violation");
        problem.setType(URI.create("https://threadtrace.com/problems/domain-rule-violation"));
        problem.setProperty("ruleCode", ex.getRuleCode());
        enrichProblem(problem, request);
        return problem;
    }

    @ExceptionHandler(ConfidentialAccessException.class)
    public ProblemDetail handleConfidentialAccess(ConfidentialAccessException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("Audience & Tenant Access Denied");
        problem.setType(URI.create("https://threadtrace.com/problems/confidential-access-denied"));
        enrichProblem(problem, request);
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationErrors(MethodArgumentNotValidException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Request input validation failed.");
        problem.setTitle("Input Validation Error");
        problem.setType(URI.create("https://threadtrace.com/problems/validation-error"));
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(fieldError.getField(), fieldError.getDefaultMessage());
        }
        problem.setProperty("fieldErrors", fieldErrors);
        enrichProblem(problem, request);
        return problem;
    }

    private void enrichProblem(ProblemDetail problem, HttpServletRequest request) {
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("timestamp", Instant.now().toString());
        String traceId = MDC.get("traceId");
        problem.setProperty("traceId", traceId != null ? traceId : "untraced");
    }
}
