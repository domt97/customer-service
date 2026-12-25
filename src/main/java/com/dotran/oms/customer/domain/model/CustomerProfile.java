package com.dotran.oms.customer.domain.model;

import com.dotran.oms.core.domain.id.CustomerId;

import java.util.Objects;

/**
 * The shopping profile of a customer (BR-USR-15), the aggregate of this service: at most one per customer. Immutable;
 * every change has a new {@link ProfileRevision}.
 */
public record CustomerProfile(CustomerId customerId, CustomerName name, PhoneNumber phone, ProfileRevision revision) {

    public CustomerProfile {
        Objects.requireNonNull(customerId, "customerId");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(phone, "phone");
        Objects.requireNonNull(revision, "revision");
    }

    public static CustomerProfile create(CustomerId customerId, CustomerName name, PhoneNumber phone) {
        return new CustomerProfile(customerId, name, phone, ProfileRevision.next());
    }

    public CustomerProfile changeTo(CustomerName newName, PhoneNumber newPhone) {
        return new CustomerProfile(customerId, newName, newPhone, ProfileRevision.next());
    }

    public boolean hasContent(CustomerName otherName, PhoneNumber otherPhone) {
        return name.equals(otherName) && phone.equals(otherPhone);
    }

    /** True when {@code seen} is this revision; null means the client saw no profile. */
    public boolean isAt(ProfileRevision seen) {
        return revision.equals(seen);
    }

    @Override
    public String toString() {
        return "CustomerProfile[customerId=" + customerId.getValue() + ", redacted]";
    }
}
