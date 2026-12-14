package com.pte.scoring.internal.vendor.llm;

/** A recording sent inline with the prompt, so the model hears the candidate itself (practice speaking). */
public record ModelAudio(String format, byte[] data) {

    public static final String WAV = "wav";

    public String mimeType() {
        return "audio/" + format;
    }

    @Override
    public String toString() {
        return "ModelAudio[" + format + ", bytes=" + (data == null ? 0 : data.length) + "]";
    }
}
