package com.dotran.oms.customer;

import com.dotran.oms.customer.support.PostgresIT;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Table customers (V1)")
class CustomersTableIT extends PostgresIT {

    private void insert(UUID id, String name, String phone) {
        jdbc.update("INSERT INTO customers (customer_id, name, phone, revision, created_at, updated_at) "
                + "VALUES (?, ?, ?, gen_random_uuid(), now(), now())", id, name, phone);
    }

    @Test
    @DisplayName("the migration created the schema and the table in an empty database")
    void migrated() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customer.flyway_schema_history WHERE version = '1' AND success",
                Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("255 emoji fit: the limit counts code points")
    void nameLimit() {
        assertThatCode(() -> insert(UUID.randomUUID(), "\uD83D\uDE00".repeat(255), "+84901234567")).doesNotThrowAnyException();
        assertThatThrownBy(() -> insert(UUID.randomUUID(), "\uD83D\uDE00".repeat(256), "+84901234567"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0901234567", "+0901234567", "+8490123", "+84 901234567", "84901234567", ""})
    @DisplayName("a phone that is not E.164 breaks ck_customers_phone; the message never quotes the row")
    void phoneCheck(String phone) {
        String name = "Lan-" + UUID.randomUUID();
        assertThatThrownBy(() -> insert(UUID.randomUUID(), name, phone))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_customers_phone")
                .satisfies(e -> {
                    for (Throwable t = e; t != null; t = t.getCause()) {
                        assertThat(t.getMessage()).doesNotContain(name);
                    }
                });
    }

    @Test
    @DisplayName("8 and 15 digits pass, 7 break the CHECK (above); 16 digits are longer than the column")
    void phoneLimits() {
        assertThatCode(() -> insert(UUID.randomUUID(), "Lan", "+84901234")).doesNotThrowAnyException();
        assertThatCode(() -> insert(UUID.randomUUID(), "Lan", "+849012345678901")).doesNotThrowAnyException();
        assertThatThrownBy(() -> insert(UUID.randomUUID(), "Lan", "+8490123456789012"))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("character varying(16)");
    }

    @Test
    @DisplayName("an empty name and a second row for a customer are refused by name")
    void nameCheckAndKey() {
        assertThatThrownBy(() -> insert(UUID.randomUUID(), "", "+84901234567")).hasMessageContaining("ck_customers_name");
        UUID lan = UUID.randomUUID();
        insert(lan, "Lan", "+84901234567");
        assertThatThrownBy(() -> insert(lan, "Lan", "+84901234567")).hasMessageContaining("customers_pkey");
    }
}
