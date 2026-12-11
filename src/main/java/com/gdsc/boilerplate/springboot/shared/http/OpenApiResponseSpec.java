package com.gdsc.boilerplate.springboot.shared.http;

import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

/** Fluent helper for configuring OpenAPI responses in module swagger docs. */
public final class OpenApiResponseSpec {

    private static final String JSON_MEDIA_TYPE = "application/json";
    private static final String ERROR_SCHEMA_REF = "#/components/schemas/ApiErrorResponse";

    private final ApiResponses responses;

    private OpenApiResponseSpec(ApiResponses responses) {
        this.responses = responses;
    }

    public static OpenApiResponseSpec on(ApiResponses responses) {
        return new OpenApiResponseSpec(responses);
    }

    public OpenApiResponseSpec ok(String description) {
        var response = responses.get("200");
        if (response == null) {
            response = new ApiResponse();
            responses.addApiResponse("200", response);
        }
        response.setDescription(description);
        return this;
    }

    public OpenApiResponseSpec created(String description) {
        return replaceSuccessStatus("201", description, true);
    }

    public OpenApiResponseSpec noContent(String description) {
        return replaceSuccessStatus("204", description, false);
    }

    public OpenApiResponseSpec error(String statusCode, String description) {
        var content = new Content().addMediaType(
            JSON_MEDIA_TYPE,
            new MediaType().schema(new Schema<>().$ref(ERROR_SCHEMA_REF))
        );
        responses.addApiResponse(
            statusCode,
            new ApiResponse().description(description).content(content)
        );
        return this;
    }

    private OpenApiResponseSpec replaceSuccessStatus(
        String statusCode,
        String description,
        boolean keepContent
    ) {
        var defaultOk = responses.remove("200");
        var response = responses.get(statusCode);
        if (response == null) {
            response = new ApiResponse();
            responses.addApiResponse(statusCode, response);
        }
        response.setDescription(description);
        if (keepContent && response.getContent() == null && defaultOk != null) {
            response.setContent(defaultOk.getContent());
        } else if (!keepContent) {
            response.setContent(null);
        }
        return this;
    }
}
