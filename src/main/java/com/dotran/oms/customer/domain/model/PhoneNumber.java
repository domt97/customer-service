package com.dotran.oms.customer.domain.model;

import com.dotran.oms.customer.domain.exception.InvalidFieldException;

import java.util.regex.Pattern;

/**
 * A phone number in E.164: {@code +}, then 8 to 15 ASCII digits, the first not 0. The client turns a national number into
 * this form, because it knows the shopper's country (BR-MER-01). Personal data: {@code toString} is redacted.
 */
public record PhoneNumber(String value) {

    private static final Pattern E164 = Pattern.compile("\\+[1-9][0-9]{7,14}");

    public PhoneNumber {
        if (value == null || !E164.matcher(value).matches()) {
            throw new InvalidFieldException("The phone number must be in international form, for example +84901234567");
        }
    }

    @Override
    public String toString() {
        return "PhoneNumber[redacted]";
    }
}
