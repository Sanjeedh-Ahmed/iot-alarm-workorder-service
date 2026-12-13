package com.marinatower.common;

import lombok.Getter;

/**
 * The one exception for expected API errors (bad input, not found, conflict).
 * RestExceptionHandler turns it into a JSON error with errorCode's HTTP status.
 *
 * Unchecked (RuntimeException) so @Transactional methods roll back when it is thrown.
 */
@Getter
public class RESTException extends RuntimeException {

    private final ErrorCode errorCode;

    public RESTException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }
}
