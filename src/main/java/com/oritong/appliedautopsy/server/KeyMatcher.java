package com.oritong.appliedautopsy.server;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Shared AE2 key identifier formatting and matching helpers.
 *
 * <p>Canonical key format: {@code "<typeId>|<keyId>"} (e.g. {@code "ae2:i|minecraft:iron_ingot"}).
 * Plain {@code "<keyId>"} strings are accepted as a fallback.
 */
final class KeyMatcher {
    static final String SEPARATOR = "|";

    private KeyMatcher() {
    }

    static String normalize(@Nullable String rawTargetKeyId) {
        return rawTargetKeyId == null ? "" : rawTargetKeyId.trim();
    }

    static String formatKeyId(@Nullable AEKey key) {
        if (key == null) {
            return "";
        }
        return key.getType().getId() + SEPARATOR + key.getId();
    }

    static boolean matches(@Nullable AEKey key, String normalizedTarget) {
        if (key == null) {
            return false;
        }
        if (normalizedTarget.isEmpty()) {
            return true;
        }
        String canonical = formatKeyId(key);
        if (canonical.equals(normalizedTarget)) {
            return true;
        }
        return key.getId().toString().equals(normalizedTarget);
    }

    static boolean patternMatches(@Nullable IPatternDetails pattern, String normalizedTarget) {
        if (pattern == null) {
            return false;
        }
        if (normalizedTarget.isEmpty()) {
            return true;
        }
        GenericStack primary = pattern.getPrimaryOutput();
        if (primary != null && matches(primary.what(), normalizedTarget)) {
            return true;
        }
        List<GenericStack> outputs = pattern.getOutputs();
        if (outputs != null) {
            for (GenericStack output : outputs) {
                if (output != null && matches(output.what(), normalizedTarget)) {
                    return true;
                }
            }
        }
        return false;
    }

    static String displayName(@Nullable AEKey key, String fallback) {
        if (key == null) {
            return fallback;
        }
        String name = key.getDisplayName().getString();
        return name != null && !name.isBlank() ? name : fallback;
    }
}
