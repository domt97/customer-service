package com.dotran.oms.customer.application.exception;

import com.dotran.oms.core.exception.BusinessException;

/** Another save came first and stored something else (409): the client loads the profile again. Nothing was written. */
public class ProfileChangedException extends BusinessException {

    public static final String CODE = "PROFILE_CHANGED";

    public ProfileChangedException() {
        super("The profile has changed, load it again", CODE);
    }
}
