package com.gdsc.boilerplate.springboot.bootstrap;

import static io.swagger.v3.oas.models.security.SecurityScheme.Type.HTTP;

import com.gdsc.boilerplate.springboot.platform.config.SwaggerProperties;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class SwaggerConfiguration {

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
            openApi
                .getComponents()
                .getSchemas()
                .values()
                .forEach(schema -> {
                    if (
                        schema instanceof io.swagger.v3.oas.models.media.Schema
                    ) {
                        io.swagger.v3.oas.models.media.Schema<?> s =
                            (io.swagger.v3.oas.models.media.Schema<?>) schema;
                        if (s.getPattern() != null) {
                            s.setPattern(null); // Remove pattern from schema
                        }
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
