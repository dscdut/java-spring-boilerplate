package com.gdsc.boilerplate.springboot.shared.security;

import java.util.List;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

public interface SecurityPolicyCustomizer {

    void customize(
        AuthorizeHttpRequestsConfigurer<
            HttpSecurity>.AuthorizationManagerRequestMatcherRegistry requests
    );

    default List<String> protectedRoutePatterns() {
        return List.of();
    }
}
