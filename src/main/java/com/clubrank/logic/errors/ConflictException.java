package com.clubrank.logic.errors;

/** The input is fine, but what is already saved does not allow it, for example a name that is taken. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
