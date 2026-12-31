package com.gdsc.boilerplate.springboot.bootstrap;

import static io.swagger.v3.oas.models.security.SecurityScheme.Type.HTTP;

import com.gdsc.boilerplate.springboot.shared.config.SwaggerProperties;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(SwaggerProperties.class)
@RequiredArgsConstructor
public class SwaggerConfig {

    private static final String BEARER_AUTH = "bearerAuth";

    private final SwaggerProperties swaggerProperties;

    @Bean
    public OpenAPI openAPI() {
        var bearer = new SecurityScheme()
            .name(BEARER_AUTH)
            .type(HTTP)
            .scheme("bearer")
            .bearerFormat("JWT");

        return new OpenAPI()
            .info(getApiInformation())
            .components(new Components().addSecuritySchemes(BEARER_AUTH, bearer));
    }

    @Bean
    public OpenApiCustomizer customizeOpenAPI() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }

            var components = openApi.getComponents();
            ModelConverters.getInstance().readAll(ApiErrorResponse.class)
                .forEach((name, schema) -> {
                    var schemas = components.getSchemas();
                    if (schemas == null || !schemas.containsKey(name)) {
                        components.addSchemas(name, schema);
                    }
                });

            var schemas = components.getSchemas();
            if (schemas == null) {
                return;
            }
            for (var schema : schemas.values()) {
                if (schema != null && schema.getPattern() != null) {
                    schema.setPattern(null);
                }
            }
        };
    }

    private Info getApiInformation() {
        var license = new License()
            .name(swaggerProperties.appLicense())
            .url(swaggerProperties.appLicenseUrl());
        var contact = new Contact()
            .name(swaggerProperties.contactName())
            .url(swaggerProperties.contactUrl())
            .email(swaggerProperties.contactMail());

        return new Info()
            .title(swaggerProperties.appName())
            .version(swaggerProperties.appVersion())
            .description(swaggerProperties.appDescription())
            .license(license)
            .contact(contact);
    }
}
