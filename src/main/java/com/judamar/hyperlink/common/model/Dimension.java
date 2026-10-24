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

    /** Maps a world registry id such as {@code minecraft:the_nether}; modded dimensions give empty. */
    public static Optional<Dimension> fromWorldId(String worldId) {
        return switch (worldId) {
            case "minecraft:overworld" -> Optional.of(OVERWORLD);
            case "minecraft:the_nether" -> Optional.of(NETHER);
            case "minecraft:the_end" -> Optional.of(END);
            default -> Optional.empty();
        };
    }
}
