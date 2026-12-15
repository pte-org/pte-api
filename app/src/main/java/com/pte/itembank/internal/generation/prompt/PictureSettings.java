package com.pte.itembank.internal.generation.prompt;

/**
 * How a Describe Image picture is made: how many paint attempts an item gets, and whether an item whose picture keeps
 * failing becomes a chart at once or waits for the person to choose. Both are generation limits set on the AI overview
 * page. Picture prompts saved before that kept them in an {@code image-settings} section, which is never sent to the
 * model.
 *
 * @param maxAttempts     paint attempts (provider failures or reviewer refusals) before giving up on the picture
 * @param fallbackToChart true to make the item again as a chart at once; false to fail it with
 *                        {@code GENERATION_IMAGE_FAILED}, so the person is asked whether to make it as a chart
 */
public record PictureSettings(int maxAttempts, boolean fallbackToChart) {

    /** The section older picture prompt versions kept these settings in. */
    public static final String SECTION_ID = "image-settings";

    /** The prompt without the settings section older versions carry: what the writer model receives. */
    public static PromptContent withoutSettings(PromptContent content) {
        return new PromptContent(content.title(), content.intro(), content.sections().stream()
                .filter(section -> !SECTION_ID.equals(section.id())).toList());
    }
}
