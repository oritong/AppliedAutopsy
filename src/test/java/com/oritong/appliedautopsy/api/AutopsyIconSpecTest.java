package com.oritong.appliedautopsy.api;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutopsyIconSpecTest {
    private static Path guiTexturesDir() {
        String prop = System.getProperty("appliedautopsy.projectDir");
        Path base = prop != null ? Path.of(prop) : Path.of(".");
        return base.resolve("src/main/resources/assets/appliedautopsy/textures/gui");
    }

    @Test
    void allElevenSpecsHaveValidFramesAndUvMath() {
        AutopsyIconSpec[] specs = AutopsyIconSpec.values();
        assertEquals(11, specs.length, "Expected exactly 11 GUI icon specs");

        for (AutopsyIconSpec spec : specs) {
            assertTrue(spec.frameCount() >= 1, spec.name() + " frameCount must be >= 1");
            assertEquals(16, spec.textureWidth(), spec.name() + " width must be 16");
            assertEquals(16 * spec.frameCount(), spec.textureHeight(), spec.name() + " height mismatch");

            for (long tick = -5; tick <= spec.totalDurationTicks() * 2L + 5; tick++) {
                int frame = spec.resolveFrame(tick);
                assertTrue(frame >= 0 && frame < spec.frameCount(),
                    spec.name() + " resolveFrame(" + tick + ") out of bounds: " + frame);

                int vOff = spec.vOffset(frame);
                assertEquals(frame * 16, vOff, spec.name() + " vOffset mismatch");
                assertEquals(0, vOff % 16, spec.name() + " vOffset must be aligned to 16");

                float v0 = spec.v0(frame);
                float v1 = spec.v1(frame);
                assertTrue(v0 >= 0.0f && v0 < v1 && v1 <= 1.0f,
                    spec.name() + " invalid UV range: [" + v0 + ", " + v1 + "]");
            }
        }
    }

    @Test
    void allTexturePngsAndMcmetasExistWithExactStripDimensions() throws IOException {
        Path guiDir = guiTexturesDir();
        assertTrue(Files.isDirectory(guiDir), "GUI textures dir missing: " + guiDir);

        for (AutopsyIconSpec spec : AutopsyIconSpec.values()) {
            Path pngPath = guiDir.resolve(spec.fileName());
            assertTrue(Files.isRegularFile(pngPath), "Missing PNG: " + pngPath);

            BufferedImage img = ImageIO.read(pngPath.toFile());
            assertNotNull(img, "Unreadable PNG: " + pngPath);
            assertEquals(16, img.getWidth(), spec.fileName() + " width must be 16");
            assertEquals(16 * spec.frameCount(), img.getHeight(),
                spec.fileName() + " height must match 16 * frameCount");

            Path mcmetaPath = guiDir.resolve(spec.fileName() + ".mcmeta");
            if (spec.isAnimated()) {
                assertTrue(Files.isRegularFile(mcmetaPath), "Missing mcmeta for animated icon: " + mcmetaPath);
            }
        }
    }
}
