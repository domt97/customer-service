package com.dotran.oms.customer.infrastructure.persistence;

import lombok.experimental.UtilityClass;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionTimedOutException;

import java.sql.SQLException;
import java.util.Set;

/** Which database failures may pass on the next try. By SQL state: Spring's exception types differ by driver path. */
@UtilityClass
public class DatabaseFailures {

    /** Lock timeout, deadlock, serialization, cancelled statement (a timeout), too many connections, server stopping. */
    private static final Set<String> BUSY = Set.of("55P03", "40P01", "40001", "57014", "53300", "57P01", "57P02", "57P03");
    /** Class 08: the connection could not be made or was lost. */
    private static final String CONNECTION = "08";

    /** The database is busy or not reachable: a lock, statement or transaction timeout, or no connection. */
    public static boolean isBusy(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof TransactionTimedOutException || cause instanceof CannotCreateTransactionException) {
                return true;
            }
            if (cause instanceof SQLException sql && sql.getSQLState() != null
                    && (BUSY.contains(sql.getSQLState()) || sql.getSQLState().startsWith(CONNECTION))) {
                return true;
            }
        }
        return false;
    }
}
