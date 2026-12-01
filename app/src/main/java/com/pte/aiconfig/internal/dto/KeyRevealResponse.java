package com.pte.aiconfig.internal.dto;

/** A stored key in clear, returned only after the password check; never logged. */
public record KeyRevealResponse(String apiKey) {

    @Override
    public String toString() {
        return "KeyRevealResponse[apiKey=****]";
    }
}
