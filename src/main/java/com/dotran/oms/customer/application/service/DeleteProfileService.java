package com.dotran.oms.customer.application.service;

import com.dotran.oms.core.annotation.UseCase;
import com.dotran.oms.customer.application.command.DeleteProfileCmd;
import com.dotran.oms.customer.application.exception.SignedInUserChangedException;
import com.dotran.oms.customer.application.repository.CustomerProfileRepository;
import com.dotran.oms.customer.application.usecase.DeleteProfileUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/** Deletes the row itself, for good (BR-USR-18). The login stays. A repeat does nothing. */
@UseCase
@RequiredArgsConstructor
public class DeleteProfileService implements DeleteProfileUseCase {

    private final CustomerProfileRepository repository;

    @Override
    @Transactional(timeout = 5)
    public void delete(DeleteProfileCmd cmd) {
        if (!cmd.customerId().equals(cmd.expectedUser())) {
            throw new SignedInUserChangedException();
        }
        repository.delete(cmd.customerId());
    }
}
