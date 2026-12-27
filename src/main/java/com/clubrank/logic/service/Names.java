package com.clubrank.logic.service;

import com.clubrank.logic.errors.InvalidInputException;

/** The name rules that players, teams and tracks share. */
final class Names {

    private Names() {
    }

    // maxLength is the size of the column, so a long name gives a clear message and not an SQL error.
    static String clean(String name, int maxLength) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty()) {
            throw new InvalidInputException("A name is required");
        }
        if (trimmed.length() > maxLength) {
            throw new InvalidInputException("A name can have at most " + maxLength + " characters");
        }
        return trimmed;
    }
}
