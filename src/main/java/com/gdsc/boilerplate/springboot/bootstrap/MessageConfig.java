package com.gdsc.boilerplate.springboot.bootstrap;

import com.gdsc.boilerplate.springboot.shared.config.AppProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

@Configuration
public class MessageConfig {

    @Bean
    MessageSource exceptionMessageSource(AppProperties properties) {
        return messageSource("classpath:/messages/exception/ExceptionMessages", properties);
    }

    @Bean
    public MessageSource validationMessageSource(AppProperties properties) {
        return messageSource("classpath:/messages/validation/ValidationMessages", properties);
    }

    @Bean
    public LocalValidatorFactoryBean getValidator(MessageSource validationMessageSource) {
        var validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(validationMessageSource);
        return validator;
    }

    private static MessageSource messageSource(String basename, AppProperties properties) {
        var source = new ReloadableResourceBundleMessageSource();
        source.setBasename(basename);
        source.setDefaultEncoding(properties.getDefaultEncoding());
        return source;
    }
}
