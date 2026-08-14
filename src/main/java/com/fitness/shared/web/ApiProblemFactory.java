package com.fitness.shared.web;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

import com.fitness.shared.error.ErrorCode;

@Component
public final class ApiProblemFactory {

    private static final URI PROBLEM_BASE = URI.create("https://api.fitness.local/problems/");

    public ProblemDetail create(
            HttpStatus status,
            ErrorCode code,
            String detail,
            HttpServletRequest request) {
        return create(status, code, detail, request, List.of());
    }

    public ProblemDetail create(
            HttpStatus status,
            ErrorCode code,
            String detail,
            HttpServletRequest request,
            List<ValidationViolation> violations) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(PROBLEM_BASE.resolve(problemSlug(code)));
        problem.setTitle(status.getReasonPhrase());
        problem.setInstance(requestUri(request));
        problem.setProperty("code", code.name());
        problem.setProperty("requestId", RequestIdFilter.get(request));
        if (!violations.isEmpty()) {
            problem.setProperty("violations", List.copyOf(violations));
        }
        return problem;
    }

    private static URI requestUri(HttpServletRequest request) {
        try {
            return URI.create(request.getRequestURI());
        } catch (IllegalArgumentException ignored) {
            return URI.create("/");
        }
    }

    private static String problemSlug(ErrorCode code) {
        String slug = code.name().toLowerCase(Locale.ROOT).replace('_', '-');
        return slug.matches("[a-z0-9-]+") ? slug : "request-failed";
    }
}
