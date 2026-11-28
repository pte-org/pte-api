package com.pte.tenancy;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The one spelling of a tax code used for storage and duplicate checks: separators and spaces are dropped and
 * letters are upper-cased, so "0101-234-567" and "0101 234 567" are the same organization as "0101234567".
 */
public final class TaxCode {

    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^A-Za-z0-9]");

    private TaxCode() {
    }

    /** {@code null} stays {@code null}. */
    public static String normalize(String taxCode) {
        if (taxCode == null) {
            return null;
        }
        return NON_ALPHANUMERIC.matcher(taxCode).replaceAll("").toUpperCase(Locale.ROOT);
    }
}
