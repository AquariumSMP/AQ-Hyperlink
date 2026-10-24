package com.judamar.hyperlink.common.model;

public class InvalidRouteException extends RuntimeException {
    private final String key;
    private final Object[] args;

    public InvalidRouteException(String key, Object... args) {
        super(key);
        this.key = key;
        this.args = args;
    }

    /** One of the {@link Errors} translation keys. */
    public String key() {
        return key;
    }

    /** Values for the {@code %s} placeholders of the translation, possibly none. */
    public Object[] args() {
        return args.clone();
    }
}
