package com.dotran.oms.customer;

import com.dotran.oms.customer.support.PostgresIT;
import com.dotran.oms.customer.support.ProfileClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpRequest;
import java.util.List;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The shipped configuration with the root logger at TRACE: real calls, good and bad, and then no line may hold a name, a
 * phone or a token (ADR 0010). A leak names its logger: pin that logger at INFO in application.yaml.
 */
@ExtendWith(OutputCaptureExtension.class)
// The JDK client is the test's own: this service never sends personal data anywhere.
@TestPropertySource(properties = {"logging.level.root=TRACE", "logging.level.jdk.internal.httpclient.debug=OFF"})
@DisplayName("No name, phone or token in any log line, at TRACE")
class PersonalDataLogIT extends PostgresIT {

    private static final String NAME = "ZQNAME";
    private static final String PHONE = "+8490555";

    /** Distinct per call, so that a leak shows which call it was: ZQNAME1 / +84905550001 ... */
    private static String name(int call) {
        return NAME + call;
    }

    private static String phone(int call) {
        return PHONE + "000" + call;
    }

    @Test
    void nothingLeaks(CapturedOutput output) {
        ProfileClient lan = customer();
        String revision = lan.save(name(1), phone(1), null).text("revision");
        assertThat(lan.get().status()).isEqualTo(200);
        assertThat(lan.save(name(2), phone(2), null).status()).isEqualTo(409);
        assertThat(lan.save(name(3), phone(3), revision).status()).isEqualTo(200);
        assertThat(lan.save(name(4) + "x".repeat(255), phone(4) + "000000", null).status()).isEqualTo(400);
        assertThat(lan.put("application/json", "{\"name\":\"" + name(5) + "\",\"phone\":" + phone(5) + "}").status())
                .isEqualTo(400);
        assertThat(lan.put("application/json", "{\"name\":" + name(6)).status()).isEqualTo(400);
        // the same as a browser page would ask: an error handler that cannot answer would leave the raw error to the log
        for (String body : List.of("{\"name\":\"" + name(5) + "\",\"phone\":" + phone(5).substring(1) + "}",
                "{\"name\":" + name(6) + "}", "{\"name\":\"" + name(6))) {
            assertThat(lan.send(lan.request("").header("Accept", "text/html").header("Content-Type", "application/json")
                    .header("X-Expected-User", lan.id.toString()).PUT(HttpRequest.BodyPublishers.ofString(body))).status())
                    .isEqualTo(400);
        }
        assertThat(lan.put("application/x-www-form-urlencoded", "name=" + name(7) + "&phone=" + phone(7)).status())
                .isEqualTo(415);
        String query = "?name=" + name(8) + "&phone=" + phone(8).replace("+", "%2B");
        assertThat(lan.send(lan.request(query).GET()).status()).isEqualTo(200);
        assertThat(lan.send(lan.request(query).DELETE()).status()).isEqualTo(400);
        assertThat(lan.send(lan.request(query).method("PATCH", HttpRequest.BodyPublishers.noBody())).status()).isEqualTo(405);
        // a constraint broken by hand, then a column that is gone: the 500s
        jdbc.execute("ALTER TABLE customers ADD CONSTRAINT ck_by_hand CHECK (name NOT LIKE '%9') NOT VALID");
        try {
            assertThat(lan.save(name(9), phone(9), lan.get().text("revision")).status()).isEqualTo(500);
        } finally {
            jdbc.execute("ALTER TABLE customers DROP CONSTRAINT ck_by_hand");
        }
        jdbc.execute("ALTER TABLE customers RENAME COLUMN phone TO phone_gone");
        try {
            assertThat(lan.save(name(1), phone(1), null).status()).isEqualTo(500);
        } finally {
            jdbc.execute("ALTER TABLE customers RENAME COLUMN phone_gone TO phone");
        }
        assertThat(lan.delete().status()).isEqualTo(204);

        String all = output.getAll();
        assertThat(all).as("the run was captured, with the stack traces of the 500s").contains(" TRACE ")
                .contains("PUT /v1/customer/me 201").contains("PUT /v1/customer/me 415")
                .contains("PSQLException(23514)").contains("PSQLException(42703)");
        String signature = lan.token.substring(lan.token.lastIndexOf('.') + 1);
        String claims = lan.token.split("\\.")[1];
        TreeSet<String> leaks = new TreeSet<>();
        for (String line : all.split("\\R")) {
            for (String secret : List.of(NAME, PHONE, PHONE.substring(1), signature, claims)) {
                if (line.contains(secret)) {
                    // logger and position only: this report must not print the values either
                    leaks.add(line.substring(0, Math.min(line.length(), line.indexOf(secret))).replaceAll("\\S*\\d{4,}\\S*", "#"));
                }
            }
        }
        assertThat(leaks).as("lines with personal data or a token, cut before it").isEmpty();
    }
}
