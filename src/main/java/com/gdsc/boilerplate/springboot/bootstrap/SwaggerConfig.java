package com.gdsc.boilerplate.springboot.bootstrap;

import static io.swagger.v3.oas.models.security.SecurityScheme.Type.HTTP;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gdsc.boilerplate.springboot.shared.config.SwaggerProperties;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityScheme;
import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class SwaggerConfig {

    private final SwaggerProperties swaggerProperties;

    @Bean
    public OpenAPI openAPI() {
        final Info apiInformation = getApiInformation();
        final Components components = new Components();

        final String schemeName = "bearerAuth";
        components.addSecuritySchemes(
            schemeName,
            new SecurityScheme()
                .name(schemeName)
                .type(HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
        );

        final OpenAPI openAPI = new OpenAPI();
        openAPI.setInfo(apiInformation);
        openAPI.setComponents(components);
        return openAPI;
    }

    @Bean
    public OpenApiCustomizer customizeOpenAPI() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }
            var components = openApi.getComponents();
            ModelConverters.getInstance()
                .readAll(ApiErrorResponse.class)
                .forEach((name, schema) -> {
                    if (components.getSchemas() == null
                        || !components.getSchemas().containsKey(name)) {
                        components.addSchemas(name, schema);
                    }
                });

            var schemas = components.getSchemas();
            if (schemas == null) {
                return;
            }
            schemas
                .values()
                .forEach(schema -> {
                    if (schema instanceof Schema<?> s
                        && s.getPattern() != null) {
                        s.setPattern(null); // Remove pattern from schema
                    }
                });
        };
    }

    private Info getApiInformation() {
        final License license = new License();
        license.setName(swaggerProperties.getAppLicense());
        license.setUrl(swaggerProperties.getAppLicenseUrl());

        final Contact contact = new Contact();
        contact.setName(swaggerProperties.getContactName());
        contact.setUrl(swaggerProperties.getContactUrl());
        contact.setEmail(swaggerProperties.getContactMail());

        final Info info = new Info();
        info.setTitle(swaggerProperties.getAppName());
        info.setVersion(swaggerProperties.getAppVersion());
        info.setDescription(swaggerProperties.getAppDescription());
        info.setLicense(license);
        info.setContact(contact);

        return info;
    }
}
