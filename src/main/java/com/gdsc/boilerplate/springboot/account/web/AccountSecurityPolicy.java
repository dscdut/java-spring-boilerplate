package com.gdsc.boilerplate.springboot.account.web;

import com.gdsc.boilerplate.springboot.account.contract.AccountPolicy;
import com.gdsc.boilerplate.springboot.platform.security.SecurityPolicyCustomizer;
import java.util.List;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

@Component
public class AccountSecurityPolicy implements SecurityPolicyCustomizer {

    private static final String ADMIN_ROUTES = "/admin/**";

    @Override
    public void customize(
        AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry requests
    ) {
        requests
            .requestMatchers(HttpMethod.GET, "/users")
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
