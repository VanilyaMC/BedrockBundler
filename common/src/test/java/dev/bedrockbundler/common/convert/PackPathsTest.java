package dev.bedrockbundler.common.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PackPathsTest {
    @Test
    void shortPathsStay() {
        assertEquals("textures/bedrockbundler/blocks/vanilya_x", PackPaths.fit("textures/bedrockbundler/blocks/vanilya_x"));
    }

    @Test
    void longPathsFitAndStayStable() {
        String a = "textures/bedrockbundler/blocks/vanilya_block_tarim4_serbetciotu_bitkisi_4_altin";
        String b = "textures/bedrockbundler/blocks/vanilya_block_tarim4_patlican_bitkisi_4_altin";
        String fa = PackPaths.fit(a);
        assertTrue((fa + "_dyed.tga").length() < 80, fa);
        assertTrue(fa.startsWith("textures/bedrockbundler/blocks/vanilya_block_tarim4_"));
        assertEquals(fa, PackPaths.fit(a));
        assertNotEquals(fa, PackPaths.fit(b));
    }
}
