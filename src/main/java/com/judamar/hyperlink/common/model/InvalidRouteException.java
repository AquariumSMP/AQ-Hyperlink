package com.judamar.hyperlink.common.model;

public class InvalidRouteException extends RuntimeException {
    private final String key;

    public InvalidRouteException(String key) {
        super(key);
        this.key = key;
    }

    /** One of the {@link Errors} translation keys. */
    public String key() {
        return key;
    }
}
