package com.dotran.oms.customer;

import com.dotran.oms.customer.support.PostgresIT;
import com.dotran.oms.customer.support.ProfileClient;
import com.dotran.oms.customer.support.ProfileClient.Answer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The profile over HTTP with real tokens and Postgres. In a race the test holds the other transaction open, waits until the
 * call is blocked by it, and then ends it (the table in oms-workspace {@code flows/customer-accounts.md}).
 */
@DisplayName("Profile (HTTP, tokens, Postgres)")
class ProfileIT extends PostgresIT {

    private static final String PHONE = "+84901234567";
    private static final String PHONE_2 = "+84907654321";

    @Autowired
    private DataSource pool;

    private int rows() {
        return jdbc.queryForObject("SELECT count(*) FROM customers", Integer.class);
    }

    private static void run(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int n = 0; n < values.length; n++) {
                statement.setObject(n + 1, values[n]);
            }
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private static void insert(Connection connection, UUID id, String name) throws SQLException {
        run(connection, "INSERT INTO customers VALUES (?, ?, '" + PHONE + "', gen_random_uuid(), now(), now())", id, name);
    }

    /** Starts {@code call}, waits until it is blocked by {@code holder}, ends the holder and returns the answer. */
    private Answer whileHeld(Connection holder, boolean commit, Supplier<Answer> call) throws Exception {
        CompletableFuture<Answer> answer = CompletableFuture.supplyAsync(call);
        long end = System.nanoTime() + 4_000_000_000L;
        while (jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'", Integer.class) == 0) {
            assertThat(answer).as("the call must wait for the other transaction").isNotDone();
            assertThat(System.nanoTime()).as("blocked in time").isLessThan(end);
            Thread.sleep(20);
        }
        if (commit) {
            holder.commit();
        } else {
            holder.rollback();
        }
        return answer.join();
    }

    private static void assertChanged(Answer answer) {
        assertThat(answer.status()).isEqualTo(409);
        assertThat(answer.text("code")).isEqualTo("PROFILE_CHANGED");
    }

    @Test
    @DisplayName("none → create → read → the same again → change → an old form → delete → repeat → none")
    void life() {
        ProfileClient lan = customer();
        assertThat(lan.get().status()).isEqualTo(404);
        assertThat(rows()).as("reading creates nothing").isZero();

        Answer created = lan.save(" Nguyễn Lan \uD83D\uDE00 ", PHONE, null);
        assertThat(created.status()).isEqualTo(201);
        assertThat(lan.get().body()).isEqualTo(created.body());
        assertThat(created.text("name")).isEqualTo(" Nguyễn Lan \uD83D\uDE00 ");
        assertThat(created.text("customerId")).isEqualTo(lan.id.toString());

        Answer again = lan.save(" Nguyễn Lan \uD83D\uDE00 ", PHONE, null);
        assertThat(again.status()).isEqualTo(200);
        assertThat(again.body()).isEqualTo(created.body());

        Answer changed = lan.save("Lan", PHONE_2, created.text("revision"));
        assertThat(changed.status()).isEqualTo(200);
        assertThat(changed.text("revision")).isNotEqualTo(created.text("revision"));
        assertThat(jdbc.queryForObject("SELECT updated_at > created_at FROM customers", Boolean.class)).isTrue();

        assertChanged(lan.save("Old form", PHONE, created.text("revision")));
        assertChanged(lan.save("No revision", PHONE, null));
        assertChanged(lan.save("Malformed revision", PHONE, "x"));
        assertThat(lan.get().body()).isEqualTo(changed.body());

        assertThat(lan.delete().status()).isEqualTo(204);
        assertThat(lan.delete().status()).isEqualTo(204);
        assertThat(rows()).as("a real delete").isZero();
        assertThat(lan.save("Lan", PHONE, changed.text("revision")).status()).isEqualTo(404);
        assertThat(rows()).isZero();
    }

    @Test
    @DisplayName("a customer never reads, changes or deletes another one's profile")
    void isolation() {
        ProfileClient lan = customer();
        ProfileClient minh = customer();
        Answer lans = lan.save("Lan", PHONE, null);

        assertThat(minh.get().status()).isEqualTo(404);
        assertThat(minh.save("Minh", PHONE_2, lans.text("revision")).status()).isEqualTo(404);
        assertThat(minh.delete().status()).isEqualTo(204);
        assertThat(minh.save("Minh", PHONE_2, null).status()).isEqualTo(201);
        assertThat(minh.delete().status()).isEqualTo(204);
        assertThat(lan.get().body()).isEqualTo(lans.body());

        // Lan's page is still open, Minh signed in from another tab
        Answer mixed = minh.send(minh.request("").header("X-Expected-User", lan.id.toString()).DELETE());
        assertThat(mixed.status()).isEqualTo(409);
        assertThat(mixed.text("code")).isEqualTo("SIGNED_IN_USER_CHANGED");
        assertThat(lan.get().body()).isEqualTo(lans.body());
    }

    @Test
    @DisplayName("two creates at once: the same content is 200, other content 409, and a create that was undone does not count")
    void twoCreates() throws Exception {
        for (String mine : List.of("Lan", "Other")) {
            ProfileClient lan = customer();
            try (Connection holder = otherTransaction()) {
                insert(holder, lan.id, "Lan");
                Answer answer = whileHeld(holder, true, () -> lan.save(mine, PHONE, null));
                if (mine.equals("Lan")) {
                    assertThat(answer.status()).isEqualTo(200);
                } else {
                    assertChanged(answer);
                }
            }
            assertThat(lan.get().text("name")).isEqualTo("Lan");
        }
        ProfileClient lan = customer();
        try (Connection holder = otherTransaction()) {
            insert(holder, lan.id, "Undone");
            assertThat(whileHeld(holder, false, () -> lan.save("Lan", PHONE, null)).status()).isEqualTo(201);
        }
    }

    @Test
    @DisplayName("two edits at once: the later one is 409 for other content, 200 for the same")
    void twoEdits() throws Exception {
        for (String mine : List.of("First", "Second")) {
            ProfileClient lan = customer();
            String revision = lan.save("Lan", PHONE, null).text("revision");
            try (Connection holder = otherTransaction()) {
                run(holder, "UPDATE customers SET name = 'First', revision = gen_random_uuid() WHERE customer_id = ?", lan.id);
                Answer answer = whileHeld(holder, true, () -> lan.save(mine, PHONE, revision));
                if (mine.equals("First")) {
                    assertThat(answer.status()).isEqualTo(200);
                } else {
                    assertChanged(answer);
                }
            }
            assertThat(lan.get().text("name")).isEqualTo("First");
        }
    }

    @Test
    @DisplayName("an edit that waits for a delete is 404; a delete that waits for an edit still deletes")
    void editAndDelete() throws Exception {
        ProfileClient lan = customer();
        String revision = lan.save("Lan", PHONE, null).text("revision");
        try (Connection holder = otherTransaction()) {
            run(holder, "DELETE FROM customers WHERE customer_id = ?", lan.id);
            Answer edit = whileHeld(holder, true, () -> lan.save("Lan N", PHONE, revision));
            assertThat(edit.status()).isEqualTo(404);
        }
        assertThat(rows()).isZero();

        lan.save("Lan", PHONE, null);
        try (Connection holder = otherTransaction()) {
            run(holder, "UPDATE customers SET name = 'Lan N', revision = gen_random_uuid() WHERE customer_id = ?", lan.id);
            assertThat(whileHeld(holder, true, lan::delete).status()).isEqualTo(204);
        }
        assertThat(rows()).isZero();
    }

    @Test
    @DisplayName("a create while the old profile is being deleted: 409 until the delete is committed, then 201")
    void createDuringDelete() throws Exception {
        ProfileClient lan = customer();
        lan.save("Lan", PHONE, null);
        try (Connection holder = otherTransaction()) {
            run(holder, "DELETE FROM customers WHERE customer_id = ?", lan.id);
            assertChanged(lan.save("Lan N", PHONE, null)); // still sees the old row, waits for nothing
            holder.commit();
        }
        assertThat(lan.save("Lan N", PHONE, null).status()).isEqualTo(201);
    }

    @Test
    @DisplayName("a read on a dead connection ends after 30 s")
    void socketTimeout() throws Exception {
        try (Connection connection = pool.getConnection()) {
            assertThat(connection.getNetworkTimeout()).isEqualTo(30_000);
        }
    }

    @Test
    @DisplayName("a row held for longer than the deadline is 503 CUSTOMER_BUSY, nothing written; repeating works")
    void heldRow() throws Exception {
        ProfileClient lan = customer();
        String revision = lan.save("Lan", PHONE, null).text("revision");
        try (Connection holder = otherTransaction()) {
            run(holder, "UPDATE customers SET updated_at = now() WHERE customer_id = ?", lan.id);
            assertBusy(lan.save("Lan N", PHONE, revision));
        }
        assertThat(lan.get().text("name")).isEqualTo("Lan");
        assertThat(lan.save("Lan N", PHONE, revision).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("no free connection within 3 s is 503 CUSTOMER_BUSY for every call")
    void exhaustedPool() throws Exception {
        ProfileClient lan = customer();
        List<Connection> all = new ArrayList<>();
        try {
            for (int n = 0; n < 10; n++) {
                all.add(pool.getConnection());
            }
            List<CompletableFuture<Answer>> answers = List.of(CompletableFuture.supplyAsync(lan::get),
                    CompletableFuture.supplyAsync(() -> lan.save("Lan", PHONE, null)),
                    CompletableFuture.supplyAsync(lan::delete));
            answers.forEach(answer -> assertBusy(answer.join()));
        } finally {
            for (Connection connection : all) {
                connection.close();
            }
        }
        assertThat(lan.get().status()).isEqualTo(404);
    }

    private static void assertBusy(Answer answer) {
        assertThat(answer.status()).isEqualTo(503);
        assertThat(answer.text("code")).isEqualTo("CUSTOMER_BUSY");
        assertThat(answer.retryAfter()).isEqualTo("1");
    }
}
