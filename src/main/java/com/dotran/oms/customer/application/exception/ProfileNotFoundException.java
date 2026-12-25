package com.dotran.oms.customer.application.exception;

import com.dotran.oms.core.exception.BusinessException;

/** The customer has no profile (404). */
public class ProfileNotFoundException extends BusinessException {

    public static final String CODE = "CUSTOMER_PROFILE_NOT_FOUND";

    public ProfileNotFoundException() {
        super("There is no profile yet", CODE);
    }
}
