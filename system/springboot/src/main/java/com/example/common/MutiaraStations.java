package com.example.common;

import java.util.Locale;
import java.util.Set;

/** Supported station codes in the uploaded Mutiara Line diagram (22 stops). */
public final class MutiaraStations {

    private static final Set<String> CODES = Set.of(
            "A01", "S02", "S03", "S04", "S05", "S06", "S07", "S08",
            "S09", "S10", "S11", "S12", "S13", "S14", "S15", "S16",
            "S17", "S18", "S19", "S20", "S30", "S31"
    );

    private MutiaraStations() {
    }

    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        return input.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean valid(String code) {
        return CODES.contains(code);
    }
}
