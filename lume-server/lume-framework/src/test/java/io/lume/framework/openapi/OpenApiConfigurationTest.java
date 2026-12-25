package io.lume.framework.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigurationTest {

    @Test
    void widensInt64IdsToEntityIdAndMarksRequiredResponseFields() {
        OpenApiConfiguration config = new OpenApiConfiguration();
        OpenAPI openApi = config.lumeOpenApi();

        ObjectSchema userResp = new ObjectSchema();
        userResp.setProperties(new LinkedHashMap<>(Map.of(
            "id", new IntegerSchema().format("int64"),
            "deptId", new IntegerSchema().format("int64"),
            "username", new StringSchema(),
            "email", new StringSchema(),
            "roleIds", new ArraySchema().items(new IntegerSchema().format("int64"))
        )));

        ObjectSchema createUserReq = new ObjectSchema();
        createUserReq.setProperties(new LinkedHashMap<>(Map.of(
            "deptId", new IntegerSchema().format("int64"),
            "username", new StringSchema()
        )));

        ObjectSchema apiRespLong = new ObjectSchema();
        apiRespLong.setProperties(new LinkedHashMap<>(Map.of(
            "code", new StringSchema(),
            "message", new StringSchema(),
            "data", new IntegerSchema().format("int64"),
            "traceId", new StringSchema()
        )));

        openApi.setComponents(new Components()
            .addSchemas("UserResponse", userResp)
            .addSchemas("CreateUserRequest", createUserReq)
            .addSchemas("ApiResponseLong", apiRespLong));

        Parameter idParam = new Parameter().name("id").in("path").schema(new IntegerSchema().format("int64"));
        openApi.path("/api/v1/iam/users/{id}", new PathItem().get(new Operation().addParametersItem(idParam)));

        config.lumeOpenApiCustomizer().customise(openApi);

        assertThat(userResp.getProperties().get("id").getTypes()).containsExactlyInAnyOrder("integer", "string");
        assertThat(userResp.getProperties().get("roleIds").getItems().getTypes()).containsExactlyInAnyOrder("integer", "string");
        assertThat(userResp.getRequired()).contains("id", "username", "roleIds");
        assertThat(userResp.getRequired()).doesNotContain("email", "deptId");

        assertThat(createUserReq.getProperties().get("deptId").getTypes()).containsExactlyInAnyOrder("integer", "string", "null");
        assertThat(apiRespLong.getProperties().get("data").getTypes()).containsExactlyInAnyOrder("integer", "string");
        assertThat(apiRespLong.getRequired()).containsExactlyInAnyOrder("code", "message", "data");
        assertThat(idParam.getSchema().getTypes()).containsExactlyInAnyOrder("integer", "string");
    }
}
