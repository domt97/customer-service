package com.dotran.oms.customer.infrastructure.security;

import com.dotran.oms.core.security.SecurityDenialListener.DenialReason;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MicrometerSecurityDenialListener")
class MicrometerSecurityDenialListenerTest {

    @Test
    @DisplayName("customer.security.denied{reason}: the reason is the only tag, never the path or method")
    void counts() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerSecurityDenialListener listener = new MicrometerSecurityDenialListener(registry);
        listener.denied(DenialReason.MISSING_TOKEN, "GET", "/v1/customer/me");
        listener.denied(DenialReason.MISSING_TOKEN, "POST", "/v1/customer/me");
        listener.denied(DenialReason.INVALID_TOKEN, "GET", "/v1/customer/me");

        assertThat(registry.get("customer.security.denied").tag("reason", "MISSING_TOKEN").counter().count()).isEqualTo(2);
        assertThat(registry.get("customer.security.denied").tag("reason", "INVALID_TOKEN").counter().count()).isEqualTo(1);
        for (Meter meter : registry.getMeters()) {
            assertThat(meter.getId().getTags()).extracting(t -> t.getKey()).containsExactly("reason");
        }
    }
}
