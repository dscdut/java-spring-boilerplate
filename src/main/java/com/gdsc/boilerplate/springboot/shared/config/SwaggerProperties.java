package com.gdsc.boilerplate.springboot.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "swagger")
public record SwaggerProperties(
    String appName,
    String appDescription,
    String appVersion,
    String appLicense,
    String appLicenseUrl,
    String contactName,
    String contactUrl,
    String contactMail
) {}
