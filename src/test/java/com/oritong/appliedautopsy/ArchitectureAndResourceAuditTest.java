package com.oritong.appliedautopsy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.oritong.appliedautopsy.api.AutopsyLangKeys;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchitectureAndResourceAuditTest {
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("%s");

    private static Path projectDir() {
        String prop = System.getProperty("appliedautopsy.projectDir");
        return prop != null ? Path.of(prop) : Path.of(".");
    }

    @Test
    void allLangKeysPresentInBothLocalesWithMatchingPlaceholdersAndNoExclamations() throws Exception {
        Path langDir = projectDir().resolve("src/main/resources/assets/appliedautopsy/lang");
        JsonObject en = JsonParser.parseString(Files.readString(langDir.resolve("en_us.json"), StandardCharsets.UTF_8))
            .getAsJsonObject();
        JsonObject zh = JsonParser.parseString(Files.readString(langDir.resolve("zh_cn.json"), StandardCharsets.UTF_8))
            .getAsJsonObject();

        List<String> expectedKeys = new ArrayList<>();
        for (Field field : AutopsyLangKeys.class.getDeclaredFields()) {
            int mods = field.getModifiers();
            if (Modifier.isPublic(mods) && Modifier.isStatic(mods) && Modifier.isFinal(mods)
                && field.getType() == String.class) {
                expectedKeys.add((String) field.get(null));
            }
        }
        assertFalse(expectedKeys.isEmpty(), "AutopsyLangKeys must declare keys");

        for (String key : expectedKeys) {
            assertTrue(en.has(key), "Missing key in en_us.json: " + key);
            assertTrue(zh.has(key), "Missing key in zh_cn.json: " + key);

            String enVal = en.get(key).getAsString();
            String zhVal = zh.get(key).getAsString();

            assertFalse(enVal.contains("!") || enVal.contains("！"), "Exclamation in en_us.json key " + key);
            assertFalse(zhVal.contains("!") || zhVal.contains("！"), "Exclamation in zh_cn.json key " + key);

            assertEquals(countPlaceholders(enVal), countPlaceholders(zhVal),
                "Placeholder mismatch between en_us and zh_cn for key " + key);
        }

        // Also ensure no stray exclamation marks in any extra keys
        for (Map.Entry<String, JsonElement> entry : en.entrySet()) {
            String v = entry.getValue().getAsString();
            assertFalse(v.contains("!") || v.contains("！"), "Exclamation in en_us.json key " + entry.getKey());
        }
        for (Map.Entry<String, JsonElement> entry : zh.entrySet()) {
            String v = entry.getValue().getAsString();
            assertFalse(v.contains("!") || v.contains("！"), "Exclamation in zh_cn.json key " + entry.getKey());
        }
    }

    @Test
    void mixinsConfigRegistersAllAccessorAndClientMixins() throws IOException {
        Path mixinsPath = projectDir().resolve("src/main/resources/appliedautopsy.mixins.json");
        JsonObject json = JsonParser.parseString(Files.readString(mixinsPath, StandardCharsets.UTF_8))
            .getAsJsonObject();
        String basePkg = json.get("package").getAsString();

        assertEquals(5, json.getAsJsonArray("mixins").size(), "Expected 5 accessor mixins");
        assertEquals(4, json.getAsJsonArray("client").size(), "Expected 4 client mixins");

        for (JsonElement el : json.getAsJsonArray("mixins")) {
            String fqcn = basePkg + "." + el.getAsString();
            assertMixinClassSourceExists(fqcn);
        }
        for (JsonElement el : json.getAsJsonArray("client")) {
            String fqcn = basePkg + "." + el.getAsString();
            assertMixinClassSourceExists(fqcn);
        }
    }

    @Test
    void zeroForbiddenImportsAndZeroServerTickPollingAndZeroReadme() throws IOException {
        Path root = projectDir();
        Path mainJava = root.resolve("src/main/java");

        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> readmes = walk
                .filter(Files::isRegularFile)
                .filter(p -> p.getFileName().toString().toLowerCase().startsWith("readme"))
                .filter(p -> !p.toString().contains(Path.of("build").toString()))
                .filter(p -> !p.toString().contains(Path.of(".gradle").toString()))
                .toList();
            assertTrue(readmes.isEmpty(), "Forbidden README files found: " + readmes);
        }

        try (Stream<Path> walk = Files.walk(mainJava)) {
            List<Path> javaFiles = walk.filter(p -> p.toString().endsWith(".java")).toList();
            for (Path file : javaFiles) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                String normalized = file.toString().replace('\\', '/');

                if (!normalized.endsWith("/platform/CapabilityBridge.java")) {
                    assertFalse(content.contains("import net.neoforged.neoforge.capabilities"),
                        "Forbidden capabilities import outside CapabilityBridge: " + file);
                }
                assertFalse(content.contains("import mekanism."),
                    "Forbidden compile-time mekanism import: " + file);

                if (normalized.contains("/server/") || normalized.contains("/compat/")) {
                    assertFalse(content.contains("ServerTickEvent"),
                        "Forbidden passive ServerTickEvent usage in " + file);
                }
                if (!normalized.contains("/client/") && !normalized.contains("/mixin/client/")) {
                    assertFalse(content.contains("import net.minecraft.client."),
                        "Client import leaked into common/server class: " + file);
                    assertFalse(content.contains("import appeng.client."),
                        "AE2 client import leaked into common/server class: " + file);
                }
            }
        }
    }

    private void assertMixinClassSourceExists(String fqcn) {
        String rel = fqcn.replace('.', '/') + ".java";
        Path src = projectDir().resolve("src/main/java").resolve(rel);
        assertTrue(Files.isRegularFile(src), "Mixin source missing for " + fqcn + " at " + src);
    }

    private static int countPlaceholders(String text) {
        Matcher m = PLACEHOLDER_PATTERN.matcher(text);
        int count = 0;
        while (m.find()) {
            count++;
        }
        return count;
    }
}
