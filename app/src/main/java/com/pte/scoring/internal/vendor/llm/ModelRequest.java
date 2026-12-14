package com.pte.scoring.internal.vendor.llm;

import com.pte.itembank.PromptDocument;
import java.util.List;
import java.util.Map;

/**
 * One structured-output call. {@code responseSchema} uses the model's OpenAPI
 * subset (type OBJECT, properties, required); images, then the recording, precede the text.
 * {@code promptKey} names the stored scoring prompt whose version in use replaces {@code systemInstruction}
 * ({@link StoredPromptModelClient}); the given instruction is only what is sent when nothing is stored.
 * {@code lockedSections} are the stored prompt's locked parts as they apply to this call (the level descriptions of
 * the answer's rubric version); empty sends the stored text as it is.
 */
public record ModelRequest(String systemInstruction, String userText, Map<String, Object> responseSchema,
                            List<ModelImage> images, ModelAudio audio, String promptKey,
                            List<PromptDocument.Section> lockedSections) {

    private static final String PARAGRAPH = "\n\n";

    public ModelRequest {
        images = images == null ? List.of() : List.copyOf(images);
        lockedSections = lockedSections == null ? List.of() : List.copyOf(lockedSections);
    }

    public ModelRequest(String systemInstruction, String userText, Map<String, Object> responseSchema,
                         List<ModelImage> images, ModelAudio audio, String promptKey) {
        this(systemInstruction, userText, responseSchema, images, audio, promptKey, List.of());
    }

    /** A call without a recording: a transcript, an essay or a picture. */
    public ModelRequest(String systemInstruction, String userText, Map<String, Object> responseSchema,
                         List<ModelImage> images) {
        this(systemInstruction, userText, responseSchema, images, null, null);
    }

    /** The same call with another system instruction (the stored prompt in use). */
    public ModelRequest withSystemInstruction(String instruction) {
        return new ModelRequest(instruction, userText, responseSchema, images, audio, promptKey, lockedSections);
    }

    /** The same call with {@code text} added after the user message. */
    public ModelRequest withUserTextAppended(String text) {
        return new ModelRequest(systemInstruction, userText + PARAGRAPH + text, responseSchema, images, audio,
                promptKey, lockedSections);
    }

    /** The same call with the locked parts of the stored prompt taken from {@code document}. */
    public ModelRequest withLockedSectionsOf(PromptDocument document) {
        return new ModelRequest(systemInstruction, userText, responseSchema, images, audio, promptKey,
                document.sections().stream().filter(PromptDocument.Section::locked).toList());
    }

    /** Sizes only: the text is a candidate's transcript or essay and must never reach a log. */
    @Override
    public String toString() {
        return "ModelRequest[textChars=" + (userText == null ? 0 : userText.length()) + ", images=" + images.size()
                + ", audio=" + (audio != null) + "]";
    }
}
