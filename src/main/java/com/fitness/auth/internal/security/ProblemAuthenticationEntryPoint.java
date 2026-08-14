package com.fitness.auth.internal.security;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import com.fitness.shared.web.ApiProblemFactory;
import com.fitness.shared.web.ProblemResponseWriter;
import com.fitness.shared.error.ErrorCode;

@Component
final class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ApiProblemFactory problems;
    private final ProblemResponseWriter writer;

    ProblemAuthenticationEntryPoint(ApiProblemFactory problems, ProblemResponseWriter writer) {
        this.problems = problems;
        this.writer = writer;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authenticationException) throws IOException, ServletException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        writer.write(response, problems.create(
                HttpStatus.UNAUTHORIZED,
                ErrorCode.AUTHENTICATION_REQUIRED,
                "A valid bearer token is required.",
                request));
    }
}
