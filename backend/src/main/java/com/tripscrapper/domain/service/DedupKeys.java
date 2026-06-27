package com.tripscrapper.domain.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;

/**
 * Computes the price-EXCLUDED dedup key for a deal (BACKLOG §7, TS-204):
 * <pre>{@code dedupKey = hash(destinationId + propertyName + checkIn + checkOut + stayPattern + channel)}</pre>
 *
 * <p>Excluding price is deliberate: a 1-cent price change must not create a
 * duplicate deal or re-fire the new-deal event.</p>
 *
 * <p>Uses SHA-256 over a delimited, normalized field string. The delimiter is a
 * unit-separator control char (U+001F) that cannot appear in the inputs, so
 * distinct field tuples can never collide by concatenation. The hash is stable
 * across JVMs and runs.</p>
 */
public final class DedupKeys {

    /** Unit separator (U+001F) — safe field delimiter not present in inputs. */
    private static final char SEP = '';

    private DedupKeys() {
    }

    /**
     * Compute the dedup key from the price-independent identity fields.
     *
     * @param destinationId destination slug/id (non-null)
     * @param propertyName  property name (non-null)
     * @param checkIn       check-in date (non-null)
     * @param checkOut      check-out date (non-null)
     * @param stayPattern   stay pattern (non-null)
     * @param channel       channel (non-null)
     * @return lowercase hex SHA-256 of the normalized field string
     */
    public static String compute(String destinationId,
                                 String propertyName,
                                 LocalDate checkIn,
                                 LocalDate checkOut,
                                 String stayPattern,
                                 String channel) {
        String canonical = norm(destinationId) + SEP
                + norm(propertyName) + SEP
                + checkIn + SEP
                + checkOut + SEP
                + norm(stayPattern) + SEP
                + norm(channel);
        return sha256Hex(canonical);
    }

    /**
     * Trim and lowercase a field so trivial whitespace/case variants map to the
     * same deal. Property names keep their internal structure; only the edges
     * are trimmed.
     */
    private static String norm(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is mandated by the JLS; this cannot happen on a valid JRE.
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
