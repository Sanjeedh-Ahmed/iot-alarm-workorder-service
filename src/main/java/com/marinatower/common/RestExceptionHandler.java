package com.marinatower.common;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;

/**
 * Turns exceptions from any controller into one JSON error format.
 * Like the global exception-mapping in struts.xml, but returns JSON.
 */
@RestControllerAdvice
public class RestExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(RestExceptionHandler.class);

    @ExceptionHandler(RESTException.class)
    public ResponseEntity<ErrorResponseContext> handleRestException(RESTException e, HttpServletRequest request) {
        return buildResponse(e.getErrorCode(), e.getMessage(), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponseContext> handleMissingBody(HttpMessageNotReadableException e, HttpServletRequest request) {
        return buildResponse(ErrorCode.VALIDATION_ERROR, "Request body is missing or unreadable", request);
    }

    /** e.g. GET /rules/abc: the id in the URL must be a number. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponseContext> handleBadUrlValue(MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        String message = "Invalid value '" + e.getValue() + "' for '" + e.getName() + "'";
        return buildResponse(ErrorCode.VALIDATION_ERROR, message, request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponseContext> handleUnknownUrl(NoResourceFoundException e, HttpServletRequest request) {
        String message = "No endpoint " + request.getMethod() + " " + request.getRequestURI();
        return buildResponse(ErrorCode.RESOURCE_NOT_FOUND, message, request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponseContext> handleWrongMethod(HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        return buildResponse(ErrorCode.METHOD_NOT_ALLOWED, e.getMessage(), request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponseContext> handleWrongContentType(HttpMediaTypeNotSupportedException e, HttpServletRequest request) {
        return buildResponse(ErrorCode.UNSUPPORTED_MEDIA_TYPE, e.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseContext> handleUnexpected(Exception e, HttpServletRequest request) {
        LOGGER.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), e);
        return buildResponse(ErrorCode.UNHANDLED_EXCEPTION, "Unexpected server error", request);
    }

    private ResponseEntity<ErrorResponseContext> buildResponse(ErrorCode errorCode, String message, HttpServletRequest request) {
        if (errorCode != ErrorCode.UNHANDLED_EXCEPTION) {
            LOGGER.warn("{} {} -> {}: {}", request.getMethod(), request.getRequestURI(), errorCode, message);
        }
        ErrorResponseContext error = new ErrorResponseContext();
        error.setTimestamp(Instant.now());
        error.setStatus(errorCode.getHttpStatus().value());
        error.setErrorCode(errorCode.name());
        error.setMessage(message);
        error.setPath(request.getRequestURI());
        return ResponseEntity.status(errorCode.getHttpStatus()).body(error);
    }
}
