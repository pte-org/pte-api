package com.pte.scoring.internal.vendor.llm;

/** An image sent inline with the prompt (e.g. the Describe Image picture). */
public record ModelImage(String mimeType, byte[] data) {

    @Override
    public String toString() {
        return "ModelImage[" + mimeType + ", bytes=" + (data == null ? 0 : data.length) + "]";
    }
}
