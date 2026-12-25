package com.dotran.oms.customer.application.service;

import com.dotran.oms.core.annotation.UseCase;
import com.dotran.oms.customer.application.command.SaveProfileCmd;
import com.dotran.oms.customer.application.dto.SavedProfile;
import com.dotran.oms.customer.application.exception.ProfileChangedException;
import com.dotran.oms.customer.application.exception.ProfileNotFoundException;
import com.dotran.oms.customer.application.exception.SignedInUserChangedException;
import com.dotran.oms.customer.application.repository.CustomerProfileRepository;
import com.dotran.oms.customer.application.usecase.SaveProfileUseCase;
import com.dotran.oms.customer.domain.model.CustomerProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Creates or changes a profile (the contract's PUT). The order of the checks is the contract's. No row is locked before the
 * write: the insert and the conditional update say whether another write came first, and then the row is read again, once.
 * READ COMMITTED is required: the second read must see what the other transaction committed.
 */
@UseCase
@RequiredArgsConstructor
public class SaveProfileService implements SaveProfileUseCase {

    private static final int PASSES = 2;

    private final CustomerProfileRepository repository;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5)
    public SavedProfile save(SaveProfileCmd cmd) {
        if (!cmd.customerId().equals(cmd.expectedUser())) {
            throw new SignedInUserChangedException();
        }
        for (int pass = 0; pass < PASSES; pass++) {
            Optional<CustomerProfile> stored = repository.find(cmd.customerId());
            Optional<SavedProfile> saved = stored.isEmpty() ? create(cmd) : change(stored.get(), cmd);
            if (saved.isPresent()) {
                return saved.get();
            }
        }
        throw new ProfileChangedException();
    }

    /** Empty when another create came first. */
    private Optional<SavedProfile> create(SaveProfileCmd cmd) {
        if (cmd.revision() != null) {
            throw new ProfileNotFoundException(); // the profile the client saw was deleted
        }
        CustomerProfile created = CustomerProfile.create(cmd.customerId(), cmd.name(), cmd.phone());
        return repository.insertIfAbsent(created) ? Optional.of(new SavedProfile(created, true)) : Optional.empty();
    }

    /** Empty when another write came first. */
    private Optional<SavedProfile> change(CustomerProfile stored, SaveProfileCmd cmd) {
        if (stored.hasContent(cmd.name(), cmd.phone())) {
            return Optional.of(new SavedProfile(stored, false)); // also a retry after a lost answer: nothing to write
        }
        if (!stored.isAt(cmd.revision())) {
            throw new ProfileChangedException();
        }
        CustomerProfile changed = stored.changeTo(cmd.name(), cmd.phone());
        return repository.update(changed, stored.revision())
                ? Optional.of(new SavedProfile(changed, false)) : Optional.empty();
    }
}
