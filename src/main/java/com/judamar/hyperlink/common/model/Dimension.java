package com.judamar.hyperlink.common.model;

import java.util.Optional;

public enum Dimension {
    OVERWORLD("overworld"),
    NETHER("nether"),
    END("end");

    private final String id;

    Dimension(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Optional<Dimension> fromId(String id) {
        for (Dimension d : values()) if (d.id.equals(id)) return Optional.of(d);
        return Optional.empty();
    }
}
