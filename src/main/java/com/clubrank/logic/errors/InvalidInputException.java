package com.clubrank.logic.errors;

/** The input breaks a rule, whatever is already saved. */
public class InvalidInputException extends RuntimeException {

    public InvalidInputException(String message) {
        super(message);
    }
}
