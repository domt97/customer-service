package com.dotran.oms.customer.application.command;

import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.domain.model.CustomerName;
import com.dotran.oms.customer.domain.model.PhoneNumber;
import com.dotran.oms.customer.domain.model.ProfileRevision;

/**
 * @param customerId   the token's user: the only one written
 * @param expectedUser the user the client's page was loaded for: only compared
 * @param revision     the revision the client saw; null when it saw no profile
 */
public record SaveProfileCmd(CustomerId customerId, CustomerId expectedUser, CustomerName name, PhoneNumber phone,
                             ProfileRevision revision) {

    @Override
    public String toString() {
        return "SaveProfileCmd[customerId=" + customerId.getValue() + ", redacted]";
    }
}
