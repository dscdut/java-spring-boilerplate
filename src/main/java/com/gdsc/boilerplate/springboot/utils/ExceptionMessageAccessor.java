package com.gdsc.boilerplate.springboot.utils;

import com.gdsc.boilerplate.springboot.configuration.AppProperties;
import com.gdsc.boilerplate.springboot.exceptions.ErrorCode;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

@Service
public class ExceptionMessageAccessor {

    private final MessageSource messageSource;
    private final Locale defaultLocale;

    public ExceptionMessageAccessor(
        @Qualifier("exceptionMessageSource") MessageSource messageSource,
        AppProperties appProperties
    ) {
        this.messageSource = messageSource;
        this.defaultLocale = Locale.forLanguageTag(
            appProperties.getDefaultLocale()
        );
    }

    public String getMessage(ErrorCode errorCode, Object... parameters) {
        return getMessage(defaultLocale, errorCode, parameters);
    }

    public String getMessage(
        Locale locale,
        ErrorCode errorCode,
        Object... parameters
    ) {
        Locale targetLocale = locale == null ? defaultLocale : locale;
        return messageSource.getMessage(
            errorCode.messageKey(),
            parameters,
            errorCode.defaultMessage(),
            targetLocale
        );
    }
}
