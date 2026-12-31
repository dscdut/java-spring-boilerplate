package com.gdsc.boilerplate.springboot.shared.http.error;

import com.gdsc.boilerplate.springboot.shared.config.AppProperties;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

@Service
public class ErrorMessages {

    private final MessageSource messageSource;
    private final Locale defaultLocale;

    public ErrorMessages(
        @Qualifier("exceptionMessageSource")
        MessageSource messageSource,
        AppProperties appProperties
    ) {
        this.messageSource = messageSource;
        this.defaultLocale = Locale.forLanguageTag(appProperties.getDefaultLocale());
    }

    public String getMessage(ErrorDescriptor error, Object... parameters) {
        return getMessage(defaultLocale, error, parameters);
    }

    public String getMessage(
        @Nullable
        Locale locale,
        ErrorDescriptor error,
        Object... parameters
    ) {
        Locale targetLocale = locale == null ? defaultLocale : locale;

        return Objects.requireNonNull(
            messageSource.getMessage(
                error.messageKey(),
                parameters,
                error.defaultMessage(),
                targetLocale
            )
        );
    }
}
