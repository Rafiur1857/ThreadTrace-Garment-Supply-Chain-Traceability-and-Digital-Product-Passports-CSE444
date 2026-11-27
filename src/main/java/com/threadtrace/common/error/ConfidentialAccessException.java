package com.threadtrace.common.error;

public class ConfidentialAccessException extends RuntimeException {
    public ConfidentialAccessException(String message) {
        super(message);
    }
}
