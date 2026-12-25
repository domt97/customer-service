package com.dotran.oms.customer.application.repository;

import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.domain.model.CustomerProfile;
import com.dotran.oms.customer.domain.model.ProfileRevision;

import java.util.Optional;

/** Every call is by customer id and runs in the caller's transaction. */
public interface CustomerProfileRepository {

    Optional<CustomerProfile> find(CustomerId customerId);

    /** False when the customer has a profile already; waits for an insert or delete of it that is still open. */
    boolean insertIfAbsent(CustomerProfile profile);

    /** Stores {@code changed} only if the row is still at {@code from}; false when it is not, or is gone. */
    boolean update(CustomerProfile changed, ProfileRevision from);

    /** Nothing happens when there is none. */
    void delete(CustomerId customerId);
}
