package com.gdsc.boilerplate.springboot.platform.http.error;

import com.gdsc.boilerplate.springboot.platform.config.AppProperties;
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

    public String getMessage(ErrorDescriptor error, Object... parameters) {
        return getMessage(defaultLocale, error, parameters);
    }

    public String getMessage(
        Locale locale,
        ErrorDescriptor error,
        Object... parameters
    ) {
        Locale targetLocale = locale == null ? defaultLocale : locale;
        return messageSource.getMessage(
            error.messageKey(),
            parameters,
            error.defaultMessage(),
            targetLocale
        );
    }
}
