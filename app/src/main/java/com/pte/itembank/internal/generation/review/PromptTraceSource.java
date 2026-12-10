package com.pte.itembank.internal.generation.review;

/** Finds the prompt lines added since the previous applied version, for the writer prompt a question is made with. */
public interface PromptTraceSource {

    PromptTrace trace(String writerKey);
}
