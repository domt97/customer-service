package com.dotran.oms.customer.infrastructure.persistence;

import com.dotran.oms.core.annotation.PersistenceAdapter;
import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.application.repository.CustomerProfileRepository;
import com.dotran.oms.customer.domain.model.CustomerName;
import com.dotran.oms.customer.domain.model.CustomerProfile;
import com.dotran.oms.customer.domain.model.PhoneNumber;
import com.dotran.oms.customer.domain.model.ProfileRevision;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;
import java.util.UUID;

@PersistenceAdapter
@RequiredArgsConstructor
public class CustomerProfilePersistenceAdapter implements CustomerProfileRepository {

    private final JdbcTemplate jdbc;

    @Override
    public Optional<CustomerProfile> find(CustomerId customerId) {
        return jdbc.query("SELECT name, phone, revision FROM customers WHERE customer_id = ?",
                (row, n) -> new CustomerProfile(customerId, new CustomerName(row.getString("name")),
                        new PhoneNumber(row.getString("phone")), new ProfileRevision(row.getString("revision"))),
                customerId.getValue()).stream().findFirst();
    }

    @Override
    public boolean insertIfAbsent(CustomerProfile profile) {
        return jdbc.update("INSERT INTO customers (customer_id, name, phone, revision, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, now(), now()) ON CONFLICT (customer_id) DO NOTHING",
                profile.customerId().getValue(), profile.name().value(), profile.phone().value(),
                uuid(profile.revision())) == 1;
    }

    @Override
    public boolean update(CustomerProfile changed, ProfileRevision from) {
        return jdbc.update("UPDATE customers SET name = ?, phone = ?, revision = ?, updated_at = now() "
                        + "WHERE customer_id = ? AND revision = ?",
                changed.name().value(), changed.phone().value(), uuid(changed.revision()),
                changed.customerId().getValue(), uuid(from)) == 1;
    }

    @Override
    public void delete(CustomerId customerId) {
        jdbc.update("DELETE FROM customers WHERE customer_id = ?", customerId.getValue());
    }

    /** Only for a revision this service made or read, never one a client sent. */
    private static UUID uuid(ProfileRevision revision) {
        return UUID.fromString(revision.value());
    }
}
