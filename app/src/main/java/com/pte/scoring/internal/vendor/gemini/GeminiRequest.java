package com.pte.scoring.internal.vendor.gemini;

import com.pte.itembank.PromptDocument;
import java.util.List;
import java.util.Map;

/**
 * One structured-output call. {@code responseSchema} uses Gemini's OpenAPI
 * subset (type OBJECT, properties, required); images, then the recording, precede the text.
 * {@code promptKey} names the stored scoring prompt whose version in use replaces {@code systemInstruction}
 * ({@link StoredPromptModelClient}); the given instruction is only what is sent when nothing is stored.
 * {@code lockedSections} are the stored prompt's locked parts as they apply to this call (the level descriptions of
 * the answer's rubric version); empty sends the stored text as it is.
 */
public record GeminiRequest(String systemInstruction, String userText, Map<String, Object> responseSchema,
                            List<GeminiImage> images, GeminiAudio audio, String promptKey,
                            List<PromptDocument.Section> lockedSections) {

    public GeminiRequest {
        images = images == null ? List.of() : List.copyOf(images);
        lockedSections = lockedSections == null ? List.of() : List.copyOf(lockedSections);
    }

    public GeminiRequest(String systemInstruction, String userText, Map<String, Object> responseSchema,
                         List<GeminiImage> images, GeminiAudio audio, String promptKey) {
        this(systemInstruction, userText, responseSchema, images, audio, promptKey, List.of());
    }

    /** A call without a recording: a transcript, an essay or a picture. */
    public GeminiRequest(String systemInstruction, String userText, Map<String, Object> responseSchema,
                         List<GeminiImage> images) {
        this(systemInstruction, userText, responseSchema, images, null, null);
    }

    /** The same call with another system instruction (the stored prompt in use). */
    public GeminiRequest withSystemInstruction(String instruction) {
        return new GeminiRequest(instruction, userText, responseSchema, images, audio, promptKey, lockedSections);
    }

    /** The same call with the locked parts of the stored prompt taken from {@code document}. */
    public GeminiRequest withLockedSectionsOf(PromptDocument document) {
        return new GeminiRequest(systemInstruction, userText, responseSchema, images, audio, promptKey,
                document.sections().stream().filter(PromptDocument.Section::locked).toList());
    }

    /** Sizes only: the text is a candidate's transcript or essay and must never reach a log. */
    @Override
    public String toString() {
        return "GeminiRequest[textChars=" + (userText == null ? 0 : userText.length()) + ", images=" + images.size()
                + ", audio=" + (audio != null) + "]";
    }
}
