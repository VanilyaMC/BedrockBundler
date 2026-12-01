package dev.bedrockbundler.common.convert;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Keeps resource pack file paths short. Geyser warns, and some Bedrock platforms fail to load a texture, when a path in
 * the pack is 80 characters or longer. A texture path without extension longer than {@link #MAX_BASE} keeps its
 * folder and the start of its name and gets a short stable hash of the full name, so the result never changes between
 * runs and two long names never collide in practice. The budget leaves room for the longest suffix we append
 * ({@code _dyed.tga}).
 */
public final class PackPaths {
    /** Longest path without extension: 79 - "_dyed.tga".length(). */
    public static final int MAX_BASE = 70;

    private PackPaths() {
    }

    /** {@code base} (a path like {@code textures/bedrockbundler/blocks/name}, no extension) shortened when needed. */
    public static String fit(String base) {
        if (base.length() <= MAX_BASE) {
            return base;
        }
        int slash = base.lastIndexOf('/');
        String dir = base.substring(0, slash + 1);
        String name = base.substring(slash + 1);
        String hash = hash(name);
        int keep = Math.max(1, MAX_BASE - dir.length() - hash.length() - 1);
        return dir + name.substring(0, Math.min(keep, name.length())) + "_" + hash;
    }

    static String hash(String value) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                b.append(String.format("%02x", d[i]));
            }
            return b.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
