package com.fitness.auth.internal.security;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import com.fitness.shared.web.ApiProblemFactory;
import com.fitness.shared.web.ProblemResponseWriter;
import com.fitness.shared.error.ErrorCode;

@Component
final class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private final ApiProblemFactory problems;
    private final ProblemResponseWriter writer;

    ProblemAccessDeniedHandler(ApiProblemFactory problems, ProblemResponseWriter writer) {
        this.problems = problems;
        this.writer = writer;
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException) throws IOException, ServletException {
        writer.write(response, problems.create(
                HttpStatus.FORBIDDEN,
                ErrorCode.ACCESS_DENIED,
                "The authenticated user is not allowed to perform this operation.",
                request));
    }
}
