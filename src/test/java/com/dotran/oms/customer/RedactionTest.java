package com.dotran.oms.customer;

import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.application.command.SaveProfileCmd;
import com.dotran.oms.customer.application.dto.SavedProfile;
import com.dotran.oms.customer.domain.model.CustomerName;
import com.dotran.oms.customer.domain.model.CustomerProfile;
import com.dotran.oms.customer.domain.model.PhoneNumber;
import com.dotran.oms.customer.infrastructure.rest.dto.ProfileResponse;
import com.dotran.oms.customer.infrastructure.rest.dto.SaveProfileRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Every type that holds a name or a phone: add a new one here. */
@DisplayName("toString never shows a name or a phone")
class RedactionTest {

    @Test
    void redacted() {
        CustomerName name = new CustomerName("Lan Secret");
        PhoneNumber phone = new PhoneNumber("+84901234567");
        CustomerProfile profile = CustomerProfile.create(CustomerId.newCustomerId(), name, phone);
        for (Object holder : List.of(name, phone, profile, new SavedProfile(profile, true),
                new SaveProfileCmd(profile.customerId(), profile.customerId(), name, phone, null),
                new SaveProfileRequest(name.value(), phone.value(), null),
                new ProfileResponse(UUID.randomUUID(), name.value(), phone.value(), "r"))) {
            assertThat(holder.toString()).as(holder.getClass().getSimpleName())
                    .doesNotContain("Secret").doesNotContain("4567").contains("redacted");
        }
    }
}
