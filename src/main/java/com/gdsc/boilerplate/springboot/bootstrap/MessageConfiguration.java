package com.gdsc.boilerplate.springboot.bootstrap;

import com.gdsc.boilerplate.springboot.platform.config.AppProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

@Configuration
public class MessageConfiguration {

    @Bean
    MessageSource exceptionMessageSource(AppProperties appProperties) {
        final ReloadableResourceBundleMessageSource messageSource =
            new ReloadableResourceBundleMessageSource();
        messageSource.setBasename(
            "classpath:/messages/exception/ExceptionMessages"
        );
        messageSource.setDefaultEncoding(appProperties.getDefaultEncoding());
        return messageSource;
    }

    @Bean
    public MessageSource validationMessageSource(AppProperties appProperties) {
        final ReloadableResourceBundleMessageSource messageSource =
            new ReloadableResourceBundleMessageSource();
        messageSource.setBasename(
            "classpath:/messages/validation/ValidationMessages"
        );
        messageSource.setDefaultEncoding(appProperties.getDefaultEncoding());
        return messageSource;
    }

    @Bean
    public LocalValidatorFactoryBean getValidator(
        MessageSource validationMessageSource
    ) {
        final LocalValidatorFactoryBean bean = new LocalValidatorFactoryBean();
        bean.setValidationMessageSource(validationMessageSource);
        return bean;
    }
}
