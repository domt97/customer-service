package com.dotran.oms.customer.domain.model;

import com.dotran.oms.customer.domain.exception.InvalidFieldException;

/**
 * A customer's name (BR-USR-15): 1 to 255 code points, not blank, no NUL and no unpaired surrogate (Postgres stores
 * neither). Kept exactly as sent, never trimmed, so a repeated save always matches. Personal data: {@code toString} is
 * redacted.
 */
public record CustomerName(String value) {

    public static final int MAX_CODE_POINTS = 255;

    public CustomerName {
        if (value == null || value.isBlank() || value.codePointCount(0, value.length()) > MAX_CODE_POINTS
                || value.codePoints().anyMatch(CustomerName::isUnstorable)) {
            throw new InvalidFieldException("The name must have 1 to " + MAX_CODE_POINTS
                    + " characters and must not be blank");
        }
    }

    /** {@code codePoints()} joins a surrogate pair, so a surrogate left over is unpaired. */
    private static boolean isUnstorable(int codePoint) {
        return codePoint == 0 || codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE;
    }

    @Override
    public String toString() {
        return "CustomerName[redacted]";
    }
}
