package com.judamar.hyperlink.common.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class DimensionTest {
    @Test
    void fromWorldId_mapsTheThreeVanillaDimensions() {
        assertEquals(Optional.of(Dimension.OVERWORLD), Dimension.fromWorldId("minecraft:overworld"));
        assertEquals(Optional.of(Dimension.NETHER), Dimension.fromWorldId("minecraft:the_nether"));
        assertEquals(Optional.of(Dimension.END), Dimension.fromWorldId("minecraft:the_end"));
    }

    @Test
    void fromWorldId_rejectsAnythingElse() {
        assertEquals(Optional.empty(), Dimension.fromWorldId("mymod:void"));
        assertEquals(Optional.empty(), Dimension.fromWorldId(""));
        assertEquals(Optional.empty(), Dimension.fromWorldId("overworld"));
    }
}
