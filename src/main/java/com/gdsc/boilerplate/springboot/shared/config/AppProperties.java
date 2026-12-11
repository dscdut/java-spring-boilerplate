package com.gdsc.boilerplate.springboot.shared.config;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String defaultEncoding = StandardCharsets.UTF_8.name();
    private String defaultLocale = Locale.ENGLISH.toLanguageTag();
    private Pagination pagination = new Pagination();

    @Getter
    @Setter
    public static class Pagination {

        private int defaultPage = 1;
        private int defaultPageSize = 10;
        private int maxPageSize = 100;
    }

    @PostConstruct
    void validatePagination() {
        if (pagination.defaultPage < 1
            || pagination.defaultPageSize < 1
            || pagination.defaultPageSize > pagination.maxPageSize) {
            throw new IllegalStateException(
                "Pagination requires default-page >= 1 and 1 <= default-page-size <="
                    + " max-page-size"
            );
        }
    }
}
