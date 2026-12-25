package com.dotran.oms.customer.infrastructure.rest.dto;

import java.util.UUID;

public record ProfileResponse(UUID customerId, String name, String phone, String revision) {

    @Override
    public String toString() {
        return "ProfileResponse[redacted]";
    }
}
