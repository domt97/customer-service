package com.dotran.oms.customer.infrastructure.rest.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** No validation annotations: a failed one can log the value (CLAUDE.md). The domain checks the fields. */
public record SaveProfileRequest(
        @Schema(description = "1 to 255 characters, stored exactly as sent", example = "Lan Nguyen",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name,
        @Schema(description = "E.164", example = "+84901234567", requiredMode = Schema.RequiredMode.REQUIRED)
        String phone,
        @Schema(description = "The revision the client loaded; left out when it saw no profile", nullable = true)
        String revision) {

    @Override
    public String toString() {
        return "SaveProfileRequest[redacted]";
    }
}
