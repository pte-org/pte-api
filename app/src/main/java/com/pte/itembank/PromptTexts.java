package com.pte.itembank;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Prompts other modules keep editable through the AI prompt pages and read at the moment they call a model: the study
 * chatbot's (the chat module supplies the text it ships with the first time) and the AI scorers' (seeded from the
 * rubric catalog), so what an AI is sent is always the version shown as in use.
 */
public interface PromptTexts {

    /** The category the chatbot's prompts are listed under on the AI prompt pages. */
    String CHATBOT_CATEGORY = "CHATBOT";

    /** The category of the prompts the AI scorers send. */
    String SCORING_CATEGORY = "SCORING";

    /**
     * A prompt in use: the text a model receives and which stored version it came from.
     *
     * @param versionPublicId   the stored version, so a score can name the exact prompt it was given
     * @param adminInstructions what the administrator wrote in the prompt's editable sections, repeated beside the
     *                          answer so it binds the model; empty when nothing was written there
     */
    record ActivePrompt(String text, int versionNo, UUID versionPublicId, String adminInstructions) {
        public ActivePrompt {
            adminInstructions = adminInstructions == null ? "" : adminInstructions;
        }

        public ActivePrompt(String text, int versionNo, UUID versionPublicId) {
            this(text, versionNo, versionPublicId, "");
        }
    }

    /** One titled part of a prompt; a part with no title is the opening, before the first section. */
    record Part(String title, String text) {
    }

    /** The text of the prompt in use, or empty when there is none. */
    Optional<String> activeText(String category, String key);

    /** The prompt in use with its version, or empty when there is none. */
    Optional<ActivePrompt> active(String category, String key);

    /**
     * The prompt in use with its locked sections taken from {@code lockedSections} (matched by id) instead of the
     * stored text, so a caller that owns those sections (the scorer's level descriptions of one rubric version) sends
     * them as they apply to the call. Only sections the prompt's kind locks are replaced; the version stays the
     * stored one. The default ignores {@code lockedSections}: an implementation without locked sections.
     */
    default Optional<ActivePrompt> active(String category, String key, List<PromptDocument.Section> lockedSections) {
        return active(category, key);
    }

    /**
     * Stored version {@code versionPublicId} of the prompt, built like {@link #active(String, String, List)}: the one
     * an exam session was pinned to, which may have been retired since. Empty when that version is not one of the
     * key's in-use or retired versions. The default finds it only while it is the version in use.
     */
    default Optional<ActivePrompt> version(String category, String key, UUID versionPublicId,
                                           List<PromptDocument.Section> lockedSections) {
        return active(category, key, lockedSections)
                .filter(prompt -> versionPublicId.equals(prompt.versionPublicId()));
    }

    /** Stores the shipped prompt when none exists yet; a prompt that exists is never changed. */
    void seedIfMissing(String category, String key, String title, List<Part> parts);
}
