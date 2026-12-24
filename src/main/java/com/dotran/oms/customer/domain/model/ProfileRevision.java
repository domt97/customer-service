package com.dotran.oms.customer.domain.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Which write of a profile a client saw. Opaque: new on every write, never reused, only compared for equality. A text this
 * service never made is therefore simply an old revision, not an error.
 */
public record ProfileRevision(String value) {

    public ProfileRevision {
        Objects.requireNonNull(value, "value");
    }

    public static ProfileRevision next() {
        return new ProfileRevision(UUID.randomUUID().toString());
    }
}
