package com.judamar.hyperlink.client.xaero;

import java.util.Optional;

/** Which Xaero's versions the route drawing was written against (RNF-004): exactly these, nothing else. */
public final class XaeroCompat {
    private XaeroCompat() {}

    public static final String WORLD_MAP_ID = "xaeroworldmap";
    public static final String WORLD_MAP_VERSION = "1.39.12";
    public static final String MINIMAP_ID = "xaerominimap";
    public static final String MINIMAP_VERSION = "25.2.10";

    public enum Verdict { ABSENT, SUPPORTED, UNSUPPORTED }

    public static Verdict verdict(Optional<String> installedVersion, String expected) {
        if (installedVersion.isEmpty()) return Verdict.ABSENT;
        return installedVersion.get().equals(expected) ? Verdict.SUPPORTED : Verdict.UNSUPPORTED;
    }

    public static String warning(String modName, String installed, String expected) {
        return "Hyperlink: " + modName + " " + installed + " found, expected " + expected
                + "; route drawing on that map is disabled";
    }
}
