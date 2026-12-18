package com.gdsc.boilerplate.springboot.iam.infrastructure.web;

import com.gdsc.boilerplate.springboot.iam.domain.model.AccountPolicy;
import com.gdsc.boilerplate.springboot.shared.security.SecurityPolicyCustomizer;
import java.util.List;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

@Component
public class AccountSecurityPolicy implements SecurityPolicyCustomizer {

    private static final String ADMIN_ROUTES = "/admin/**";

    @Override
    public void customize(
        AuthorizeHttpRequestsConfigurer<
            HttpSecurity>.AuthorizationManagerRequestMatcherRegistry requests
    ) {
        requests
            .requestMatchers(HttpMethod.GET, "/users")
            .hasAuthority(AccountPolicy.ADMIN)
            .requestMatchers(HttpMethod.HEAD, "/users")
            .hasAuthority(AccountPolicy.ADMIN)
            .requestMatchers(EndpointRequest.to("metrics"))
            .hasAuthority(AccountPolicy.ADMIN)
            .requestMatchers(ADMIN_ROUTES)
            .hasAuthority(AccountPolicy.ADMIN)
            .requestMatchers(HttpMethod.PUT, "/users")
            .hasAuthority(AccountPolicy.MEMBER);
    }

    @Override
    public List<String> protectedRoutePatterns() {
        return List.of(ADMIN_ROUTES);
    }
}
