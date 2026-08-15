package com.fitness.shared.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.accept.InvalidApiVersionException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final int REJECTED_VALUE_LIMIT = 128;
    private final ApiProblemFactory problems;

    public GlobalExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> apiException(ApiException exception, HttpServletRequest request) {
        return response(exception.status(), exception.code(), exception.getMessage(), request);
    }

    @ExceptionHandler(BindException.class)
    ResponseEntity<ProblemDetail> binding(BindException exception, HttpServletRequest request) {
        List<ValidationViolation> violations = exception.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::toViolation)
                .toList();
        ProblemDetail problem = problems.create(
                HttpStatus.BAD_REQUEST,
                ErrorCode.VALIDATION_FAILED,
                "One or more request fields are invalid.",
                request,
                violations);
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> constraintViolation(
            ConstraintViolationException exception,
            HttpServletRequest request) {
        List<ValidationViolation> violations = exception.getConstraintViolations().stream()
                .map(GlobalExceptionHandler::toViolation)
                .toList();
        ProblemDetail problem = problems.create(
                HttpStatus.BAD_REQUEST,
                ErrorCode.VALIDATION_FAILED,
                "One or more request values are invalid.",
                request,
                violations);
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ProblemDetail> methodValidation(
            HandlerMethodValidationException exception,
            HttpServletRequest request) {
        ProblemDetail problem = problems.create(
                HttpStatus.BAD_REQUEST,
                ErrorCode.VALIDATION_FAILED,
                "One or more request values are invalid.",
                request,
                methodViolations(exception));
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST, "The request body is malformed.", request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ProblemDetail> mediaType(
            HttpMediaTypeNotSupportedException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                "The request content type is not supported.",
                request);
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    ResponseEntity<ProblemDetail> notAcceptable(
            HttpMediaTypeNotAcceptableException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.NOT_ACCEPTABLE,
                ErrorCode.NOT_ACCEPTABLE,
                "The requested response media type is not available.",
                request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ProblemDetail> methodNotAllowed(
            HttpRequestMethodNotSupportedException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.METHOD_NOT_ALLOWED,
                ErrorCode.METHOD_NOT_ALLOWED,
                "The HTTP method is not supported for this resource.",
                request);
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    ResponseEntity<ProblemDetail> notFound(Exception exception, HttpServletRequest request) {
        return response(
                HttpStatus.NOT_FOUND,
                ErrorCode.RESOURCE_NOT_FOUND,
                "The requested resource was not found.",
                request);
    }

    @ExceptionHandler({MissingRequestHeaderException.class, MissingServletRequestParameterException.class})
    ResponseEntity<ProblemDetail> missingInput(Exception exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, ErrorCode.MISSING_REQUEST_VALUE, "A required request value is missing.", request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> typeMismatch(
            MethodArgumentTypeMismatchException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.BAD_REQUEST,
                ErrorCode.MALFORMED_REQUEST,
                "A request value has an invalid format.",
                request);
    }

    @ExceptionHandler(InvalidApiVersionException.class)
    ResponseEntity<ProblemDetail> apiVersion(InvalidApiVersionException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, ErrorCode.UNSUPPORTED_API_VERSION, "The requested API version is not supported.", request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integrity(DataIntegrityViolationException exception, HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, ErrorCode.DATA_CONFLICT, "The request conflicts with existing data.", request);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> optimisticLock(
            OptimisticLockingFailureException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.PRECONDITION_FAILED,
                ErrorCode.STALE_RESOURCE_VERSION,
                "The resource was changed by another request.",
                request);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> responseStatus(ResponseStatusException exception, HttpServletRequest request) {
        HttpStatus status = status(exception.getStatusCode());
        return response(status, ErrorCode.REQUEST_FAILED, status.getReasonPhrase(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> accessDenied(
            AccessDeniedException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.FORBIDDEN,
                ErrorCode.ACCESS_DENIED,
                "You do not have permission to perform this operation.",
                request
        );
    }

    /**
     * Every authentication failure looks the same from the outside: the same status, the same code
     * and the same sentence, whether the address is unknown, the password is wrong or the attempt
     * was rate limited. The cause is logged at debug and never returned.
     */
    @ExceptionHandler(BadCredentialsException.class)
    ResponseEntity<ProblemDetail> badCredentials(
            BadCredentialsException exception,
            HttpServletRequest request) {
        LOGGER.debug("Rejected an authentication attempt");
        return response(
                HttpStatus.UNAUTHORIZED,
                ErrorCode.INVALID_CREDENTIALS,
                "Invalid email address or password.",
                request
        );
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception exception, HttpServletRequest request) {
        LOGGER.error("Unhandled request failure", exception);
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorCode.INTERNAL_ERROR,
                "An unexpected error occurred.",
                request);
    }

    private ResponseEntity<ProblemDetail> response(
            HttpStatus status,
            ErrorCode code,
            String detail,
            HttpServletRequest request) {
        return ResponseEntity.status(status).body(problems.create(status, code, detail, request));
    }

    private static ValidationViolation toViolation(FieldError error) {
        String message = error.getDefaultMessage() == null ? "is invalid" : error.getDefaultMessage();
        String code = error.getCode() == null ? "INVALID" : error.getCode();
        return new ValidationViolation(error.getField(), safeValue(error.getField(), error.getRejectedValue()), code, message);
    }

    private static ValidationViolation toViolation(ConstraintViolation<?> violation) {
        String field = violation.getPropertyPath().toString();
        String code = violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
        return new ValidationViolation(field, safeValue(field, violation.getInvalidValue()), code, violation.getMessage());
    }

    private static List<ValidationViolation> methodViolations(HandlerMethodValidationException exception) {
        List<ValidationViolation> violations = new ArrayList<>();
        for (ParameterValidationResult result : exception.getParameterValidationResults()) {
            if (result instanceof ParameterErrors errors && errors.hasFieldErrors()) {
                errors.getFieldErrors().stream()
                        .map(GlobalExceptionHandler::toViolation)
                        .forEach(violations::add);
                continue;
            }
            String field = parameterName(result);
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                ConstraintViolation<?> constraintViolation = unwrapConstraintViolation(result, error);
                Object rejectedValue = constraintViolation == null
                        ? result.getArgument()
                        : constraintViolation.getInvalidValue();
                String code = constraintViolation == null
                        ? resolvableCode(error)
                        : constraintViolation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
                violations.add(new ValidationViolation(
                        field,
                        safeValue(field, rejectedValue),
                        code,
                        resolvableMessage(error)));
            }
        }
        for (MessageSourceResolvable error : exception.getCrossParameterValidationResults()) {
            violations.add(new ValidationViolation(
                    "request",
                    null,
                    resolvableCode(error),
                    resolvableMessage(error)));
        }
        return List.copyOf(violations);
    }

    private static String parameterName(ParameterValidationResult result) {
        String name = result.getMethodParameter().getParameterName();
        String field = name == null
                ? "arg" + result.getMethodParameter().getParameterIndex()
                : name;
        return result.getContainerIndex() == null
                ? field
                : field + "[" + result.getContainerIndex() + "]";
    }

    private static @Nullable ConstraintViolation<?> unwrapConstraintViolation(
            ParameterValidationResult result,
            MessageSourceResolvable error) {
        try {
            return result.unwrap(error, ConstraintViolation.class);
        } catch (IllegalArgumentException | UnsupportedOperationException ignored) {
            return null;
        }
    }

    private static String resolvableCode(MessageSourceResolvable error) {
        String[] codes = error.getCodes();
        if (codes == null || codes.length == 0 || codes[0].isBlank()) {
            return "INVALID";
        }
        int qualifier = codes[0].indexOf('.');
        return qualifier < 0 ? codes[0] : codes[0].substring(0, qualifier);
    }

    private static String resolvableMessage(MessageSourceResolvable error) {
        return error.getDefaultMessage() == null ? "is invalid" : error.getDefaultMessage();
    }

    private static @Nullable String safeValue(String field, @Nullable Object rejectedValue) {
        if (rejectedValue == null) {
            return null;
        }
        String normalizedField = field.toLowerCase(Locale.ROOT);
        if (normalizedField.contains("password")
                || normalizedField.contains("secret")
                || normalizedField.contains("token")
                || normalizedField.contains("email")) {
            return "[redacted]";
        }
        String value = String.valueOf(rejectedValue);
        return value.length() <= REJECTED_VALUE_LIMIT
                ? value
                : value.substring(0, REJECTED_VALUE_LIMIT) + "...";
    }

    private static HttpStatus status(HttpStatusCode statusCode) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        return status == null ? HttpStatus.INTERNAL_SERVER_ERROR : status;
    }
}
