package com.gdsc.boilerplate.springboot.configuration;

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
    private Roles roles = new Roles();
    private Pagination pagination = new Pagination();
    private Database database = new Database();

    @Getter
    @Setter
    public static class Roles {

        private String admin = "ADMIN";
        private String member = "MEMBER";
    }

    @Getter
    @Setter
    public static class Pagination {

        private int defaultPage = 1;
        private int defaultPageSize = 10;
        private int maxPageSize = 100;
    }

    @Getter
    @Setter
    public static class Database {

        private String emailUniqueConstraint = "uk_users_email";
    }
}
