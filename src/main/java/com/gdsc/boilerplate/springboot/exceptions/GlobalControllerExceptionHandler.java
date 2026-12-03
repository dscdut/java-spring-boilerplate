package com.gdsc.boilerplate.springboot.exceptions;

import jakarta.validation.ConstraintViolationException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
@Slf4j
public class GlobalControllerExceptionHandler {

    private static final Pattern CAMEL = Pattern.compile("([a-z0-9])([A-Z])");

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        ConstraintViolationException.class,
    })
    ResponseEntity<ApiErrorResponse> validation(Exception exception) {
        List<ApiErrorResponse.Field> fields;
        if (exception instanceof MethodArgumentNotValidException invalid) {
            fields = invalid
                .getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error ->
                    new ApiErrorResponse.Field(
                        wireName(error.getField()),
                        fieldCode(error.getCode())
                    )
                )
                .distinct()
                .sorted(
                    Comparator.comparing(
                        ApiErrorResponse.Field::field
                    ).thenComparing(ApiErrorResponse.Field::code)
                )
                .toList();
        } else {
            fields = ((ConstraintViolationException) exception)
                .getConstraintViolations()
                .stream()
                .map(error ->
                    new ApiErrorResponse.Field(
                        wireName(
                            error
                                .getPropertyPath()
                                .toString()
                                .replaceAll("^.*\\.", "")
                        ),
                        fieldCode(
                            error
                                .getConstraintDescriptor()
                                .getAnnotation()
                                .annotationType()
                                .getSimpleName()
                        )
                    )
                )
                .distinct()
                .sorted(
                    Comparator.comparing(
                        ApiErrorResponse.Field::field
                    ).thenComparing(ApiErrorResponse.Field::code)
                )
                .toList();
        }
        return response(
            HttpStatus.BAD_REQUEST,
            ApiErrorResponse.validation("Request validation failed", fields)
        );
    }

    @ExceptionHandler({
        InvalidAuthenticationException.class,
        AuthenticationException.class,
    })
    ResponseEntity<ApiErrorResponse> unauthorized(Exception ex) {
        return error(
            HttpStatus.UNAUTHORIZED,
            "UNAUTHORIZED",
            "Authentication is required or invalid"
        );
    }

    @ExceptionHandler({
        UserIdNotExistsException.class,
        RoleIdNotExistsException.class,
        OrderIdNotExistsException.class,
        NotFoundException.class,
    })
    ResponseEntity<ApiErrorResponse> notFound(Exception ex) {
        return error(
            HttpStatus.NOT_FOUND,
            "NOT_FOUND",
            "The requested resource was not found"
        );
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    ResponseEntity<ApiErrorResponse> conflict(Exception ex) {
        return error(
            HttpStatus.CONFLICT,
            "EMAIL_ALREADY_EXISTS",
            "Email already exists"
        );
    }

    @ExceptionHandler(PaymentGatewayException.class)
    ResponseEntity<ApiErrorResponse> upstream(PaymentGatewayException ex) {
        var response = ResponseEntity.status(HttpStatus.BAD_GATEWAY);
        if (ex.getLocalOrderId() != null) response.header(
            HttpHeaders.LOCATION,
            "/api/orders/payments/" + ex.getLocalOrderId() + "/capture"
        );
        return response.body(
            ApiErrorResponse.of(
                "PAYMENT_GATEWAY_ERROR",
                "The upstream payment service could not complete the request"
            )
        );
    }

    @ExceptionHandler({
        UnauthorizedAdminDeleteOtherAdminsException.class,
        AccessDeniedException.class,
    })
    ResponseEntity<ApiErrorResponse> forbidden(Exception ex) {
        return error(
            HttpStatus.FORBIDDEN,
            "FORBIDDEN",
            "You do not have permission to perform this action"
        );
    }

    @ExceptionHandler(InvalidSyntaxException.class)
    ResponseEntity<ApiErrorResponse> invalidSyntax(InvalidSyntaxException ex) {
        return response(
            HttpStatus.BAD_REQUEST,
            ApiErrorResponse.validation(
                "Request validation failed",
                ex.getFields()
            )
        );
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> other(Exception ex) {
        if (
            ex instanceof HttpMessageNotReadableException ||
            ex instanceof MethodArgumentTypeMismatchException
        ) {
            return error(
                HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST",
                "Request is invalid"
            );
        }
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatus status = HttpStatus.valueOf(
                errorResponse.getStatusCode().value()
            );
            String code = switch (status) {
                case NOT_FOUND -> "NOT_FOUND";
                case METHOD_NOT_ALLOWED -> "METHOD_NOT_ALLOWED";
                case UNSUPPORTED_MEDIA_TYPE -> "UNSUPPORTED_MEDIA_TYPE";
                case BAD_REQUEST -> "INVALID_REQUEST";
                default -> "REQUEST_ERROR";
            };
            return response(
                status,
                errorResponse.getHeaders(),
                ApiErrorResponse.of(code, status.getReasonPhrase())
            );
        }
        log.error("Unhandled request failure", ex);
        return error(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "INTERNAL_SERVER_ERROR",
            "An unexpected error occurred"
        );
    }

    private ResponseEntity<ApiErrorResponse> error(
        HttpStatus status,
        String code,
        String message
    ) {
        return response(status, ApiErrorResponse.of(code, message));
    }

    private ResponseEntity<ApiErrorResponse> response(
        HttpStatus status,
        ApiErrorResponse body
    ) {
        return response(status, HttpHeaders.EMPTY, body);
    }

    private ResponseEntity<ApiErrorResponse> response(
        HttpStatus status,
        HttpHeaders headers,
        ApiErrorResponse body
    ) {
        return ResponseEntity.status(status).headers(headers).body(body);
    }

    private static String wireName(String field) {
        return CAMEL.matcher(field)
            .replaceAll("$1_$2")
            .toLowerCase(Locale.ROOT);
    }

    private static String fieldCode(String constraint) {
        if (constraint == null) return "INVALID";
        return switch (constraint) {
            case "NotBlank", "NotEmpty", "NotNull" -> "REQUIRED";
            case "Email", "Pattern" -> "INVALID_FORMAT";
            case
                "Positive",
                "PositiveOrZero",
                "Min",
                "Max",
                "DecimalMin",
                "DecimalMax" -> "OUT_OF_RANGE";
            case "Size", "Length" -> "INVALID_LENGTH";
            default -> "INVALID";
        };
    }
}
