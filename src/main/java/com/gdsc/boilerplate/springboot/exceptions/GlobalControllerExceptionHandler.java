package com.gdsc.boilerplate.springboot.exceptions;

import com.gdsc.boilerplate.springboot.utils.ExceptionMessageAccessor;
import jakarta.validation.ConstraintViolationException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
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

    private final ExceptionMessageAccessor messageAccessor;

    public GlobalControllerExceptionHandler() {
        this.messageAccessor = null;
    }

    @Autowired
    public GlobalControllerExceptionHandler(
        ExceptionMessageAccessor messageAccessor
    ) {
        this.messageAccessor = messageAccessor;
    }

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
            ApiErrorResponse.validation(
                resolveMessage(ErrorCode.VALIDATION_FAILED),
                fields
            )
        );
    }

    @ExceptionHandler({
        InvalidAuthenticationException.class,
        AuthenticationException.class,
    })
    ResponseEntity<ApiErrorResponse> unauthorized(Exception ex) {
        return error(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED);
    }

    @ExceptionHandler({
        UserIdNotExistsException.class,
        RoleIdNotExistsException.class,
        OrderIdNotExistsException.class,
        NotFoundException.class,
    })
    ResponseEntity<ApiErrorResponse> notFound(Exception ex) {
        return error(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND);
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    ResponseEntity<ApiErrorResponse> conflict(Exception ex) {
        return error(HttpStatus.CONFLICT, ErrorCode.EMAIL_ALREADY_EXISTS);
    }

    @ExceptionHandler(PaymentGatewayException.class)
    public ResponseEntity<ApiErrorResponse> upstream(
        PaymentGatewayException ex
    ) {
        var response = ResponseEntity.status(HttpStatus.BAD_GATEWAY);
        if (ex.getLocalOrderId() != null) {
            response.header(
                HttpHeaders.LOCATION,
                "/api/orders/payments/" + ex.getLocalOrderId() + "/capture"
            );
        }
        return response.body(
            ApiErrorResponse.of(
                ErrorCode.PAYMENT_GATEWAY_ERROR.code(),
                resolveMessage(ErrorCode.PAYMENT_GATEWAY_ERROR)
            )
        );
    }

    @ExceptionHandler({
        UnauthorizedAdminDeleteOtherAdminsException.class,
        AccessDeniedException.class,
    })
    ResponseEntity<ApiErrorResponse> forbidden(Exception ex) {
        return error(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN);
    }

    @ExceptionHandler(InvalidSyntaxException.class)
    ResponseEntity<ApiErrorResponse> invalidSyntax(InvalidSyntaxException ex) {
        return response(
            HttpStatus.BAD_REQUEST,
            ApiErrorResponse.validation(
                resolveMessage(ErrorCode.VALIDATION_FAILED),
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
            return error(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
        }
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatus status = HttpStatus.valueOf(
                errorResponse.getStatusCode().value()
            );
            ErrorCode errorCode = switch (status) {
                case NOT_FOUND -> ErrorCode.NOT_FOUND;
                case METHOD_NOT_ALLOWED -> ErrorCode.METHOD_NOT_ALLOWED;
                case UNSUPPORTED_MEDIA_TYPE -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
                case BAD_REQUEST -> ErrorCode.INVALID_REQUEST;
                default -> ErrorCode.REQUEST_ERROR;
            };
            return response(
                status,
                errorResponse.getHeaders(),
                ApiErrorResponse.of(errorCode.code(), status.getReasonPhrase())
            );
        }
        log.error("Unhandled request failure", ex);
        return error(
            HttpStatus.INTERNAL_SERVER_ERROR,
            ErrorCode.INTERNAL_SERVER_ERROR
        );
    }

    private ResponseEntity<ApiErrorResponse> error(
        HttpStatus status,
        ErrorCode errorCode
    ) {
        return response(
            status,
            ApiErrorResponse.of(errorCode.code(), resolveMessage(errorCode))
        );
    }

    private String resolveMessage(ErrorCode errorCode) {
        return messageAccessor != null
            ? messageAccessor.getMessage(errorCode)
            : errorCode.defaultMessage();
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
