package io.lume.framework.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OpenAPI 3.1 metadata and contract-alignment configuration
 * (rendered by Scalar at {@code /docs} in dev; Swagger UI is intentionally excluded).
 * <p>
 * Aligns generated OpenAPI 3.1 schemas with {@code JsSafeLongSerializer} (64-bit Snowflake IDs as
 * {@code integer | string}) and marks non-nullable response record fields as {@code required} so
 * {@code pnpm api:gen} ({@code openapi-typescript}) stays directly compatible with {@code lume-web}.
 */
@Configuration
public class OpenApiConfiguration {

    private static final String BEARER_SCHEME = "BearerAuth";

    private static final Set<String> NULLABLE_RESPONSE_FIELDS = Set.of(
        "avatar",
        "captchaKey",
        "clientIp",
        "component",
        "contentType",
        "createdAt",
        "deptId",
        "deptIds",
        "deptName",
        "description",
        "details",
        "email",
        "errorMessage",
        "httpMethod",
        "icon",
        "imageDataUri",
        "lastLoginAt",
        "leader",
        "loginAt",
        "message",
        "operatorId",
        "operatorName",
        "path",
        "permission",
        "phone",
        "publishedAt",
        "readAt",
        "requestUri",
        "tone",
        "traceId",
        "updatedAt",
        "userAgent",
        "userId"
    );

    @Bean
    public OpenAPI lumeOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Lume API")
                .version("1.0.0")
                .description("Lume modular monolith OpenAPI 3.1 specification"))
            .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
            .components(new Components()
                .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                    .name("Authorization")
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("Token")));
    }

    @Bean
    public OpenApiCustomizer lumeOpenApiCustomizer() {
        return openApi -> {
            if (openApi == null) {
                return;
            }
            if (openApi.getComponents() != null && openApi.getComponents().getSchemas() != null) {
                openApi.getComponents().getSchemas().forEach(OpenApiConfiguration::customizeComponentSchema);
            }
            if (openApi.getPaths() != null) {
                openApi.getPaths().values().forEach(OpenApiConfiguration::customizePathItem);
            }
        };
    }

    @SuppressWarnings("rawtypes")
    private static void customizeComponentSchema(String schemaName, Schema<?> schema) {
        if (schema == null || schema.getProperties() == null) {
            return;
        }
        Map<String, Schema> props = schema.getProperties();
        boolean isApiResponse = schemaName.startsWith("ApiResponse");
        boolean isPageResult = schemaName.startsWith("PageResult");
        boolean isResponseObject = isResponseSchema(schemaName);

        Set<String> required = new LinkedHashSet<>();
        if (schema.getRequired() != null) {
            required.addAll(schema.getRequired());
        }

        for (Map.Entry<String, Schema> entry : props.entrySet()) {
            String fieldName = entry.getKey();
            Schema<?> propSchema = entry.getValue();
            if (propSchema == null) {
                continue;
            }

            if (isEntityIdProperty(schemaName, fieldName)) {
                widenInt64ToEntityId(propSchema, "deptId".equals(fieldName) && schemaName.endsWith("Request"));
            }

            if (isApiResponse) {
                if ("code".equals(fieldName) || "message".equals(fieldName)) {
                    required.add(fieldName);
                } else if ("data".equals(fieldName) && !schemaName.equals("ApiResponseVoid")) {
                    required.add(fieldName);
                }
            } else if (isPageResult) {
                if (Set.of("items", "total", "page", "pageSize").contains(fieldName)) {
                    required.add(fieldName);
                }
            } else if (isResponseObject && !NULLABLE_RESPONSE_FIELDS.contains(fieldName)) {
                required.add(fieldName);
            }
        }

        if (!required.isEmpty()) {
            schema.setRequired(new ArrayList<>(required));
        }
    }

    private static void customizePathItem(PathItem pathItem) {
        if (pathItem == null) {
            return;
        }
        customizeParameters(pathItem.getParameters());
        for (Operation op : pathItem.readOperations()) {
            if (op == null) {
                continue;
            }
            customizeParameters(op.getParameters());
        }
    }

    private static void customizeParameters(List<Parameter> parameters) {
        if (parameters == null) {
            return;
        }
        for (Parameter param : parameters) {
            if (param != null && param.getSchema() != null && isEntityIdName(param.getName())) {
                widenInt64ToEntityId(param.getSchema(), false);
            }
        }
    }

    private static void widenInt64ToEntityId(Schema<?> schema, boolean nullable) {
        if (schema == null) {
            return;
        }
        if ("array".equals(schema.getType()) || (schema.getTypes() != null && schema.getTypes().contains("array"))) {
            widenInt64ToEntityId(schema.getItems(), false);
            return;
        }
        boolean isInt64 = "int64".equals(schema.getFormat())
            && ("integer".equals(schema.getType()) || (schema.getTypes() != null && schema.getTypes().contains("integer")));
        if (!isInt64) {
            return;
        }
        Set<String> types = new LinkedHashSet<>();
        types.add("integer");
        types.add("string");
        if (nullable) {
            types.add("null");
        }
        schema.setType(null);
        schema.setTypes(types);
    }

    private static boolean isEntityIdProperty(String schemaName, String fieldName) {
        if ("ApiResponseLong".equals(schemaName) && "data".equals(fieldName)) {
            return true;
        }
        return isEntityIdName(fieldName);
    }

    private static boolean isEntityIdName(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        return "id".equals(name) || name.endsWith("Id") || name.endsWith("Ids");
    }

    private static boolean isResponseSchema(String schemaName) {
        return schemaName.endsWith("Response")
            || schemaName.endsWith("View")
            || schemaName.endsWith("Result")
            || schemaName.endsWith("Metrics")
            || schemaName.endsWith("Stat");
    }
}
