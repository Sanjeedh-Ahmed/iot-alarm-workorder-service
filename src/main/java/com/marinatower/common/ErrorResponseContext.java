package com.marinatower.common;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** JSON body of every error response. */
@Getter
@Setter
public class ErrorResponseContext {

    private Instant timestamp;
    private int status;
    private String errorCode;
    private String message;
    private String path;
}
