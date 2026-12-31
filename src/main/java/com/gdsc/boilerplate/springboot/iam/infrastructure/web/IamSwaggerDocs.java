package com.gdsc.boilerplate.springboot.iam.infrastructure.web;

import com.gdsc.boilerplate.springboot.shared.http.OpenApiResponseSpec;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.Map;
import java.util.function.Consumer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class IamSwaggerDocs {

    private static final String CONCURRENT_EMAIL_CONFLICT =
        "Email already exists or a concurrent account write conflicted";
    private static final String LOCK_UNAVAILABLE = "ACCOUNT_LOCK_UNAVAILABLE";

    private static void listUsers(OpenApiResponseSpec spec) {
        spec
            .ok("Users returned")
            .error("400", "Invalid pagination")
            .error("401", "Authentication required")
            .error("403", "Forbidden");
    }

    private static final Map<String, Consumer<OpenApiResponseSpec>> ENDPOINT_RESPONSES = Map.of(
        "deleteUser",
        spec -> spec
            .noContent("User deleted")
            .error("400", "Invalid user id")
            .error("401", "Authentication required")
            .error("403", "Forbidden")
            .error("404", "User not found")
            .error("503", LOCK_UNAVAILABLE),

        "updateUser_1",
        spec -> spec
            .ok("User updated")
            .error("400", "Invalid request")
            .error("401", "Authentication required")
            .error("403", "Forbidden")
            .error("404", "User not found")
            .error("409", "Duplicate email, concurrent write conflict or LAST_ADMIN_REQUIRED")
            .error("503", LOCK_UNAVAILABLE),

        "filterUser",
        IamSwaggerDocs::listUsers,
        "listUsersAfter",
        IamSwaggerDocs::listUsers,

        "loginRequest",
        spec -> spec
            .ok("Login successful")
            .error("400", "Invalid request")
            .error("401", "Invalid credentials")
            .error("500", "Authentication service failure"),

        "updateUser",
        spec -> spec
            .ok("User updated")
            .error("400", "Invalid request")
            .error("401", "Authentication required")
            .error("403", "Forbidden")
            .error("409", CONCURRENT_EMAIL_CONFLICT)
            .error("503", LOCK_UNAVAILABLE),

        "registrationRequest",
        spec -> spec
            .created("Registration successful")
            .error("400", "Invalid request")
            .error("409", "Email already exists")
            .error("503", LOCK_UNAVAILABLE)
    );

    @Bean
    OperationCustomizer iamOperationCustomizer() {
        return (operation, handlerMethod) -> {
            var spec = ENDPOINT_RESPONSES.get(operation.getOperationId());
            if (spec == null) {
                return operation;
            }

            if (operation.getResponses() == null) {
                operation.setResponses(new ApiResponses());
            }
            spec.accept(OpenApiResponseSpec.on(operation.getResponses()));
            return operation;
        };
    }
}
