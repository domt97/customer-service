package com.dotran.oms.customer.application.exception;

import com.dotran.oms.core.exception.BusinessException;

/** The page was loaded for another user than the one signed in now (409). Nothing was written. */
public class SignedInUserChangedException extends BusinessException {

    public static final String CODE = "SIGNED_IN_USER_CHANGED";

    public SignedInUserChangedException() {
        super("Another user is signed in now, load the page again", CODE);
    }
}
