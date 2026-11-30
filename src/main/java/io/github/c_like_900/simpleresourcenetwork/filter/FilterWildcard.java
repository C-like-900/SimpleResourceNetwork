package io.github.c_like_900.simpleresourcenetwork.filter;

import java.util.Locale;

/**
 * Zero-allocation wildcard matching and validation for terminal search queries and filter rules. Supports {@code *} as
 * a multi-character wildcard across full identifiers, namespace paths, and display names.
 */
public final class FilterWildcard {
    private FilterWildcard() {}

    public static boolean hasWildcard(String text) {
        return text != null && text.indexOf('*') >= 0;
    }

    /**
     * Checks whether a saved rule value is a valid wildcard pattern for {@code ITEM}, {@code TAG}, or {@code MOD}.
     * Requires at least one non-wildcard alphanumeric character so bare {@code *} cannot silently match every item.
     */
    public static boolean isValidRulePattern(String value, boolean allowColon) {
        if (value == null || value.isBlank() || value.length() > TerminalFilter.MAX_IDENTIFIER || !hasWildcard(value)) {
            return false;
        }
        boolean hasSignificantChar = false;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            boolean lowerAlphaNum = (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9');
            boolean punctuation =
                    ch == '_' || ch == '-' || ch == '.' || ch == '*' || (allowColon && (ch == ':' || ch == '/'));
            if (!lowerAlphaNum && !punctuation) {
                return false;
            }
            if (lowerAlphaNum || ch == '_') {
                hasSignificantChar = true;
            }
        }
        return hasSignificantChar;
    }

    /** Case-insensitive glob matching where {@code *} matches zero or more characters. */
    public static boolean matchesGlob(String pattern, String text) {
        if (pattern == null || text == null) {
            return false;
        }
        int pIdx = 0;
        int tIdx = 0;
        int starIdx = -1;
        int matchIdx = 0;
        int pLen = pattern.length();
        int tLen = text.length();

        while (tIdx < tLen) {
            if (pIdx < pLen
                    && Character.toLowerCase(pattern.charAt(pIdx)) == Character.toLowerCase(text.charAt(tIdx))) {
                pIdx++;
                tIdx++;
            } else if (pIdx < pLen && pattern.charAt(pIdx) == '*') {
                starIdx = pIdx;
                matchIdx = tIdx;
                pIdx++;
            } else if (starIdx != -1) {
                pIdx = starIdx + 1;
                matchIdx++;
                tIdx = matchIdx;
            } else {
                return false;
            }
        }
        while (pIdx < pLen && pattern.charAt(pIdx) == '*') {
            pIdx++;
        }
        return pIdx == pLen;
    }

    /**
     * Matches a search token against {@code text}: substring when no {@code *} is present, or wildcard find otherwise.
     */
    public static boolean matchesSearch(String query, String text) {
        if (query == null || query.isEmpty()) {
            return true;
        }
        if (text == null || text.isEmpty()) {
            return false;
        }
        if (!hasWildcard(query)) {
            return text.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
        }
        return matchesGlob("*" + query + "*", text);
    }

    /** Matches either a full {@code namespace:path} identifier or (when pattern has no {@code :}) its path portion. */
    public static boolean matchesIdentifierOrPath(String pattern, String namespacedValue) {
        if (matchesGlob(pattern, namespacedValue)) {
            return true;
        }
        if (pattern.indexOf(':') < 0) {
            int colon = namespacedValue.indexOf(':');
            if (colon >= 0 && matchesGlob(pattern, namespacedValue.substring(colon + 1))) {
                return true;
            }
        }
        return false;
    }

    public static String namespaceOf(String namespacedValue) {
        int colon = namespacedValue.indexOf(':');
        return colon >= 0 ? namespacedValue.substring(0, colon) : "";
    }

    public static String pathOf(String namespacedValue) {
        int colon = namespacedValue.indexOf(':');
        return colon >= 0 ? namespacedValue.substring(colon + 1) : namespacedValue;
    }
}
