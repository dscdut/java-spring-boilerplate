package com.gdsc.boilerplate.springboot.utils;

import java.util.Locale;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

@Service
public class GeneralMessageAccessor {

    private final MessageSource messageSource;

    GeneralMessageAccessor(
        @Qualifier("generalMessageSource") MessageSource messageSource
    ) {
        this.messageSource = messageSource;
    }

    public String getMessage(Locale locale, String key, Object... parameter) {
        if (Objects.isNull(locale)) {
            return messageSource.getMessage(
                key,
                parameter,
                ProjectConstants.DEFAULT_LOCALE
            );
        }

        return messageSource.getMessage(key, parameter, locale);
    }
}
