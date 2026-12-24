package com.dotran.oms.customer.application.dto;

import com.dotran.oms.customer.domain.model.CustomerProfile;

/** The profile as it is stored now; {@code created} when this call made it. */
public record SavedProfile(CustomerProfile profile, boolean created) {
}
