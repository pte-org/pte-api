package com.pte.itembank.internal.generation.prompt.version.checklist;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Makes the key a new reviewer criterion is answered under, from the name an editor gave it. */
public final class ChecklistKeys {

    public static final int MAX_LENGTH = 40;
    private static final String FALLBACK = "criterion";
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9]+");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern VALID = Pattern.compile("^[a-z][a-zA-Z0-9]{0,39}$");
    /** Field names of the reviewer's reply: a criterion named like one would be read as that field. */
    public static final Set<String> RESERVED = Set.of("checks", "verdict", "fixSuggestion", "requirements", "applicable", "ok",
            "note", "estimated");

    private ChecklistKeys() {
    }

    /** A camelCase key from the name, unique among {@code taken}; accents removed, never a reserved word. */
    public static String newKey(String name, Set<String> taken) {
        String base = camelCase(name);
        if (!VALID.matcher(base).matches()) {
            base = FALLBACK;
        }
        String key = base;
        for (int suffix = 2; taken.contains(key) || RESERVED.contains(key); suffix++) {
            String digits = String.valueOf(suffix);
            key = base.substring(0, Math.min(base.length(), MAX_LENGTH - digits.length())) + digits;
        }
        return key;
    }

    static String camelCase(String name) {
        String plain = MARKS.matcher(Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)).replaceAll("")
                .replace('đ', 'd').replace('Đ', 'D');
        StringBuilder key = new StringBuilder();
        Matcher word = WORD.matcher(plain);
        while (word.find()) {
            String part = word.group().toLowerCase(Locale.ROOT);
            key.append(key.isEmpty() ? part : Character.toUpperCase(part.charAt(0)) + part.substring(1));
        }
        return key.length() > MAX_LENGTH ? key.substring(0, MAX_LENGTH) : key.toString();
    }
}
