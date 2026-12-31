package com.gdsc.boilerplate.springboot.bootstrap;

import com.gdsc.boilerplate.springboot.iam.infrastructure.bearer.ForbiddenHandler;
import com.gdsc.boilerplate.springboot.iam.infrastructure.bearer.JwtAuthFilter;
import com.gdsc.boilerplate.springboot.iam.infrastructure.bearer.UnauthorizedHandler;
import com.gdsc.boilerplate.springboot.shared.config.SecurityProperties;
import com.gdsc.boilerplate.springboot.shared.security.SecurityPolicyCustomizer;
import jakarta.servlet.DispatcherType;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final SecurityProperties securityProperties;
    private final UnauthorizedHandler unauthorizedHandler;
    private final ForbiddenHandler accessDeniedHandler;

    @Bean
    public AuthenticationManager authenticationManager(
        AuthenticationConfiguration configuration
    ) {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public RequestMatcher publicPostRequestMatcher(List<SecurityPolicyCustomizer> customizers) {
        var paths = PathPatternRequestMatcher.withDefaults();
        var protectedRoutes = customizers.stream()
            .flatMap(customizer -> customizer.protectedRoutePatterns().stream())
            .map(paths::matcher)
            .toList();
        var publicPosts = securityProperties.getPublicPostPaths().stream()
            .map(path -> paths.matcher(HttpMethod.POST, path))
            .toList();

        return request -> protectedRoutes.stream().noneMatch(matcher -> matcher.matches(request))
            && publicPosts.stream().anyMatch(matcher -> matcher.matches(request));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        JwtAuthFilter jwtAuthFilter,
        RequestMatcher publicPostRequestMatcher,
        List<SecurityPolicyCustomizer> customizers
    ) {
        var publicPaths = securityProperties.getPublicPaths().toArray(String[]::new);

        return http
            .cors(Customizer.withDefaults())
            // Browsers send cookies automatically. API clients supply their own bearer header.
            .csrf(
                csrf -> csrf
                    .csrfTokenRepository(new CookieCsrfTokenRepository())
                    .ignoringRequestMatchers(
                        publicPostRequestMatcher,
                        request -> request.getCookies() == null,
                        jwtAuthFilter::hasBearerToken
                    )
            )
            .logout(logout -> logout.disable())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(requests -> {
                requests.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD)
                    .permitAll();

                // Spring Security uses the first matching rule. Protect module routes first.
                customizers.forEach(customizer -> customizer.customize(requests));
                requests.requestMatchers(publicPostRequestMatcher).permitAll();
                requests.requestMatchers(publicPaths).permitAll();
                requests.anyRequest().authenticated();
            })
            .exceptionHandling(
                handling -> handling
                    .authenticationEntryPoint(unauthorizedHandler)
                    .accessDeniedHandler(accessDeniedHandler)
            )
            .sessionManagement(
                session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        var cors = securityProperties.getCors();
        var configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(cors.getAllowedOrigins());
        configuration.setAllowedMethods(cors.getAllowedMethods());
        configuration.setAllowedHeaders(cors.getAllowedHeaders());
        configuration.setExposedHeaders(cors.getExposedHeaders());
        configuration.setAllowCredentials(cors.isAllowCredentials());
        configuration.setMaxAge(cors.getMaxAge());
        configuration.validateAllowCredentials();

        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
