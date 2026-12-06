package com.gdsc.boilerplate.springboot.platform.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "security")
public class SecurityProperties {

    private List<String> publicPostPaths = new ArrayList<>(
        List.of("/auth/login", "/auth/register")
    );
    private List<String> publicPaths = new ArrayList<>(
        List.of(
            "/actuator/health",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/api-docs"
        )
    );
    private Cors cors = new Cors();

    @Getter
    @Setter
    public static class Cors {

        private List<String> allowedOrigins = new ArrayList<>();
        private List<String> allowedMethods = new ArrayList<>(
            List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        );
        private List<String> allowedHeaders = new ArrayList<>(
            List.of(
                "Authorization",
                "Content-Type",
                "Accept",
                "Origin",
                "X-Requested-With"
            )
        );
        private List<String> exposedHeaders = new ArrayList<>(
            List.of("Location")
        );
        private boolean allowCredentials = false;
        private Duration maxAge = Duration.ofHours(1);
    }
}
