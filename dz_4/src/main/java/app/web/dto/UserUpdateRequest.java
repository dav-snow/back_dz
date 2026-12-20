package app.web.dto;

import app.domain.Role;
import com.fasterxml.jackson.annotation.JsonCreator;
import tools.jackson.databind.JsonNode;

public record UserUpdateRequest(Role role, Boolean enabled) {

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    static UserUpdateRequest fromJson(JsonNode body) {
        if (!body.isObject()) {
            throw new IllegalArgumentException("Ожидается объект JSON");
        }
        JsonNode role = body.get("role");
        JsonNode enabled = body.get("enabled");
        if (role != null && !role.isString()) {
            throw new IllegalArgumentException("Роль должна быть строкой USER или ADMIN");
        }
        if (enabled != null && !enabled.isBoolean()) {
            throw new IllegalArgumentException("Поле enabled должно быть логическим");
        }
        return new UserUpdateRequest(
                role == null ? null : Role.valueOf(role.asString()),
                enabled == null ? null : enabled.booleanValue());
    }
}
