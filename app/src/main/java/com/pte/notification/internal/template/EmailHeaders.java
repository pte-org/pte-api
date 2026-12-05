package com.pte.notification.internal.template;

/** Helpers for e-mail header values. */
final class EmailHeaders {

    private EmailHeaders() {
    }

    /** Header values must stay on one line, whatever a user typed into the name. */
    static String singleLine(String value) {
        return value == null ? "" : value.replaceAll("[\r\n]+", " ").trim();
    }
}
