package com.gdsc.boilerplate.springboot.exceptions;

import com.gdsc.boilerplate.springboot.utils.ExceptionMessageAccessor;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ApiErrorWriter {

    private final JsonMapper mapper;
    private final ExceptionMessageAccessor messageAccessor;

    public ApiErrorWriter(
        JsonMapper mapper,
        ExceptionMessageAccessor messageAccessor
    ) {
        this.mapper = mapper;
        this.messageAccessor = messageAccessor;
    }

    public void write(
        HttpServletResponse response,
        HttpStatus status,
        ErrorCode errorCode
    ) throws IOException {
        write(
            response,
            status,
            errorCode.code(),
            messageAccessor.getMessage(errorCode)
        );
    }

    public void write(
        HttpServletResponse response,
        HttpStatus status,
        String code,
        String message
    ) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        mapper.writeValue(
            response.getWriter(),
            ApiErrorResponse.of(code, message)
        );
    }
}
