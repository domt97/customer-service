package com.dotran.oms.customer.domain.model;

import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.domain.exception.InvalidFieldException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Name, phone, revision and profile")
class ProfileValuesTest {

    private static final String EMOJI = "\uD83D\uDE00";

    @ParameterizedTest
    @ValueSource(strings = {"L", "  Lan  ", "Nguyễn Thị Lan", "O'Brien; DROP TABLE", "\u00A0", "a\nb"})
    @DisplayName("a name is kept exactly as sent (a no-break space is not blank, as for order's recipientName)")
    void nameKept(String name) {
        assertThat(new CustomerName(name).value()).isEqualTo(name);
    }

    @Test
    @DisplayName("255 code points pass, 256 do not: an emoji counts as one")
    void nameLimit() {
        assertThat(new CustomerName(EMOJI.repeat(255)).value()).hasSize(510);
        assertThatThrownBy(() -> new CustomerName(EMOJI.repeat(256))).isInstanceOf(InvalidFieldException.class);
        assertThatThrownBy(() -> new CustomerName("a".repeat(256))).isInstanceOf(InvalidFieldException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "\t\n", "\u2003", "Lan\u0000", "Lan\uD83D", "\uDE00Lan", "\uDE00\uD83D"})
    @DisplayName("no name, a blank one, a NUL and an unpaired surrogate are refused, never repeated")
    void nameRefused(String name) {
        assertThatThrownBy(() -> new CustomerName(name)).isInstanceOf(InvalidFieldException.class)
                .hasMessage("The name must have 1 to 255 characters and must not be blank");
    }

    @ParameterizedTest
    @ValueSource(strings = {"+84901234", "+84901234567", "+849012345678901"})
    @DisplayName("a phone has 8 to 15 digits")
    void phone(String phone) {
        assertThat(new PhoneNumber(phone).value()).isEqualTo(phone);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "+8490123", "+8490123456789012", "0901234567", "+0901234567", "84901234567", "+84 901234567",
            "+84901234567 ", "+84901234567\n", "+84-901-234", "++84901234", "+８４９０１２３４５６７", "+84901234a"})
    @DisplayName("anything that is not E.164 is refused, never repeated")
    void phoneRefused(String phone) {
        assertThatThrownBy(() -> new PhoneNumber(phone)).isInstanceOf(InvalidFieldException.class)
                .hasMessage("The phone number must be in international form, for example +84901234567");
    }

    @Test
    @DisplayName("a change has a new revision; a text the service never made is just an old one")
    void revisions() {
        CustomerProfile lan = CustomerProfile.create(CustomerId.newCustomerId(), new CustomerName("Lan"),
                new PhoneNumber("+84901234567"));
        CustomerProfile changed = lan.changeTo(new CustomerName("Lan N"), lan.phone());

        assertThat(changed.revision()).isNotEqualTo(lan.revision());
        assertThat(changed.customerId()).isEqualTo(lan.customerId());
        assertThat(lan.isAt(new ProfileRevision(lan.revision().value()))).isTrue();
        assertThat(lan.isAt(changed.revision())).isFalse();
        assertThat(lan.isAt(null)).isFalse();
        assertThat(lan.isAt(new ProfileRevision(""))).isFalse();
        assertThat(lan.hasContent(new CustomerName("Lan"), new PhoneNumber("+84901234567"))).isTrue();
        assertThat(lan.hasContent(new CustomerName("lan"), lan.phone())).isFalse();
        assertThat(lan.hasContent(lan.name(), new PhoneNumber("+84901234568"))).isFalse();
    }
}
