package com.dotran.oms.customer.application.command;

import com.dotran.oms.core.domain.id.CustomerId;

/**
 * @param customerId   the token's user: the only one deleted
 * @param expectedUser the user the client's page was loaded for: only compared
 */
public record DeleteProfileCmd(CustomerId customerId, CustomerId expectedUser) {
}
