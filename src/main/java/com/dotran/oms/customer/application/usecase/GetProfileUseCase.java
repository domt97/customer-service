package com.dotran.oms.customer.application.usecase;

import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.domain.model.CustomerProfile;

public interface GetProfileUseCase {

    CustomerProfile get(CustomerId customerId);
}
