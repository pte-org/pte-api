package com.pte.scoring.internal.vendor.llm;

import com.pte.itembank.PromptTexts;
import com.pte.scoring.internal.vendor.FeedbackLanguage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Sends a scoring call with the system prompt that is in use on the AI prompt pages, so what an examiner or teacher
 * reads there is exactly what the model was given. A call that names a prompt key gets the stored version in use;
 * when nothing is stored yet (before the first seed) the scorer's own catalog-built text is sent. Either way the
 * response says which one went out, with a hash of the exact text, for the score detail.
 */
public class StoredPromptModelClient implements StructuredModelClient {

    private final StructuredModelClient delegate;
    private final PromptTexts prompts;

    public StoredPromptModelClient(StructuredModelClient delegate, PromptTexts prompts) {
        this.delegate = delegate;
        this.prompts = prompts;
    }

    @Override
    public ModelResponse generate(ModelRequest request) {
        if (request.promptKey() == null) {
            return delegate.generate(request.withSystemInstruction(FeedbackLanguage.apply(request.systemInstruction())));
        }
        // The locked level descriptions follow the answer's rubric version, never whichever version is ACTIVE now.
        Optional<PromptTexts.ActivePrompt> stored = (request.lockedSections().isEmpty()
                ? prompts.active(PromptTexts.SCORING_CATEGORY, request.promptKey())
                : prompts.active(PromptTexts.SCORING_CATEGORY, request.promptKey(), request.lockedSections()))
                .filter(prompt -> !prompt.text().isBlank());
        ModelRequest chosen = stored.map(prompt -> {
            ModelRequest withPrompt = request.withSystemInstruction(prompt.text());
            // The administrator's own instructions are repeated beside the answer, where the model weighs them most.
            return prompt.adminInstructions().isBlank() ? withPrompt : withPrompt.withUserTextAppended(prompt.adminInstructions());
        }).orElse(request);
        // The student's feedback language goes after the prompt in use, stored or not, so it is never replaced.
        ModelRequest sent = chosen.withSystemInstruction(FeedbackLanguage.apply(chosen.systemInstruction()));
        PromptUsed used = stored
                .map(prompt -> new PromptUsed(request.promptKey(), PromptUsed.SOURCE_STORED, prompt.versionNo(),
                        prompt.versionPublicId(), sha256(sent.systemInstruction())))
                .orElseGet(() -> new PromptUsed(request.promptKey(), PromptUsed.SOURCE_CATALOG, null, null,
                        sha256(sent.systemInstruction())));
        return delegate.generate(sent).withPrompt(used);
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
