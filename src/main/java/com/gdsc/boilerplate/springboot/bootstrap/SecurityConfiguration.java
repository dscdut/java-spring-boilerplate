package com.gdsc.boilerplate.springboot.bootstrap;

import com.gdsc.boilerplate.springboot.access.bearer.ApiAccessDeniedHandler;
import com.gdsc.boilerplate.springboot.access.bearer.JwtAuthenticationEntryPoint;
import com.gdsc.boilerplate.springboot.access.bearer.JwtAuthenticationFilter;
import com.gdsc.boilerplate.springboot.platform.config.SecurityProperties;
import com.gdsc.boilerplate.springboot.platform.security.SecurityPolicyCustomizer;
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
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfiguration {

    private final SecurityProperties securityProperties;
    private final JwtAuthenticationEntryPoint unauthorizedHandler;
    private final ApiAccessDeniedHandler accessDeniedHandler;

    @Bean
    public AuthenticationManager authenticationManager(
        final AuthenticationConfiguration authenticationConfiguration
    ) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    public RequestMatcher publicPostRequestMatcher(
        List<SecurityPolicyCustomizer> customizers
    ) {
        var paths = PathPatternRequestMatcher.withDefaults();
        var protectedRoutes = customizers
            .stream()
            .flatMap(customizer -> customizer.protectedRoutePatterns().stream())
            .map(paths::matcher)
            .toList();
        var publicPosts = securityProperties
            .getPublicPostPaths()
            .stream()
            .map(path -> paths.matcher(HttpMethod.POST, path))
            .toList();
        return request ->
            protectedRoutes
                .stream()
                .noneMatch(matcher -> matcher.matches(request)) &&
            publicPosts.stream().anyMatch(matcher -> matcher.matches(request));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        JwtAuthenticationFilter jwtAuthenticationFilter,
        RequestMatcher publicPostRequestMatcher,
        List<SecurityPolicyCustomizer> customizers
    ) throws Exception {
        //@formatter:off

        return http.cors(Customizer.withDefaults()).csrf(csrf -> csrf.disable())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(requests -> {
                    requests.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll();
                    customizers.forEach(customizer -> customizer.customize(requests));
                    requests
                        .requestMatchers(publicPostRequestMatcher).permitAll()
                        .requestMatchers(securityProperties.getPublicPaths().toArray(String[]::new)).permitAll()
                        .anyRequest().authenticated();
                })
                .exceptionHandling(handling -> handling.authenticationEntryPoint(unauthorizedHandler).accessDeniedHandler(accessDeniedHandler))
                .sessionManagement(management -> management.sessionCreationPolicy(SessionCreationPolicy.STATELESS)).build();

        //@formatter:on
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        SecurityProperties.Cors cors = securityProperties.getCors();
        configuration.setAllowedOrigins(cors.getAllowedOrigins());
        configuration.setAllowedMethods(cors.getAllowedMethods());
        configuration.setAllowedHeaders(cors.getAllowedHeaders());
        configuration.setExposedHeaders(cors.getExposedHeaders());
        configuration.setAllowCredentials(cors.isAllowCredentials());
        configuration.setMaxAge(cors.getMaxAge());

        configuration.validateAllowCredentials();

        UrlBasedCorsConfigurationSource source =
            new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
