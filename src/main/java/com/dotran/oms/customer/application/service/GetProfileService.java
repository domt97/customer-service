package com.dotran.oms.customer.application.service;

import com.dotran.oms.core.annotation.UseCase;
import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.application.exception.ProfileNotFoundException;
import com.dotran.oms.customer.application.repository.CustomerProfileRepository;
import com.dotran.oms.customer.application.usecase.GetProfileUseCase;
import com.dotran.oms.customer.domain.model.CustomerProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
public class GetProfileService implements GetProfileUseCase {

    private final CustomerProfileRepository repository;

    @Override
    @Transactional(readOnly = true, timeout = 5)
    public CustomerProfile get(CustomerId customerId) {
        return repository.find(customerId).orElseThrow(ProfileNotFoundException::new);
    }
}
