package com.dotran.oms.customer.domain.exception;

/** A value the domain refuses. The message is a sentence for the customer and never repeats the value. */
public class InvalidFieldException extends RuntimeException {

    public InvalidFieldException(String message) {
        super(message);
    }
}
