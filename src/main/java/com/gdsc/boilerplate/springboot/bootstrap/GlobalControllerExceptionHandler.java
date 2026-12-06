package com.gdsc.boilerplate.springboot.bootstrap;

import com.gdsc.boilerplate.springboot.platform.http.error.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.platform.http.error.ErrorResponseBuilder;
import com.gdsc.boilerplate.springboot.platform.http.error.InvalidSyntaxException;
import com.gdsc.boilerplate.springboot.platform.http.error.PlatformErrorCode;
import jakarta.validation.ConstraintViolationException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
@Slf4j
public class GlobalControllerExceptionHandler {

    private static final Pattern CAMEL = Pattern.compile("([a-z0-9])([A-Z])");

    private final ErrorResponseBuilder errors;

    public GlobalControllerExceptionHandler() {
        this.errors = new ErrorResponseBuilder();
    }

    @Autowired
    public GlobalControllerExceptionHandler(ErrorResponseBuilder errors) {
        this.errors = errors;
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
        return errors.validation(fields);
    }

    @ExceptionHandler(InvalidSyntaxException.class)
    ResponseEntity<ApiErrorResponse> invalidSyntax(InvalidSyntaxException ex) {
        return errors.validation(ex.getFields());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> other(Exception ex) {
        if (
            ex instanceof HttpMessageNotReadableException ||
            ex instanceof MethodArgumentTypeMismatchException
        ) {
            return errors.error(
                HttpStatus.BAD_REQUEST,
                PlatformErrorCode.INVALID_REQUEST
            );
        }
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatus status = HttpStatus.valueOf(
                errorResponse.getStatusCode().value()
            );
            PlatformErrorCode errorCode = switch (status) {
                case NOT_FOUND -> PlatformErrorCode.NOT_FOUND;
                case METHOD_NOT_ALLOWED -> PlatformErrorCode.METHOD_NOT_ALLOWED;
                case UNSUPPORTED_MEDIA_TYPE -> PlatformErrorCode.UNSUPPORTED_MEDIA_TYPE;
                case BAD_REQUEST -> PlatformErrorCode.INVALID_REQUEST;
                default -> PlatformErrorCode.REQUEST_ERROR;
            };
            return errors.response(
                status,
                errorResponse.getHeaders(),
                ApiErrorResponse.of(errorCode.code(), status.getReasonPhrase())
            );
        }
        log.error("Unhandled request failure", ex);
        return errors.error(
            HttpStatus.INTERNAL_SERVER_ERROR,
            PlatformErrorCode.INTERNAL_SERVER_ERROR
        );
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
            case "Size", "Length", "MaxUtf8Bytes" -> "INVALID_LENGTH";
            default -> "INVALID";
        };
    }
}
