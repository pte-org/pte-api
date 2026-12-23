package com.pte.itembank.internal.generation.llm;

/** Chat completion that must return one JSON object, for the generator and the reviewer. */
public interface LlmGateway {

    /**
     * @return the raw JSON text of the assistant message
     * @throws LlmProviderException classified provider failure (never carries the prompt or response body)
     */
    String completeJson(LlmRole role, String systemPrompt, String userPrompt);

    /**
     * The same call, never streamed to the live view: for a call that is no agent's writing (reading a topic hint),
     * so the screen does not show it as a draft or a review.
     */
    default String completeJsonUnstreamed(LlmRole role, String systemPrompt, String userPrompt) {
        return completeJson(role, systemPrompt, userPrompt);
    }

    /**
     * The same call with one image in front of the user text, for reviewing a drawn chart. A gateway that cannot send
     * images refuses the call.
     */
    default String completeJsonWithImage(LlmRole role, String systemPrompt, String userPrompt, String mimeType,
                                         byte[] image) {
        throw new LlmProviderException(LlmFailureType.REJECTED);
    }

    /**
     * Paints one PNG from a text description, for a Describe Image picture. A gateway without an image model refuses.
     *
     * @throws LlmProviderException classified provider failure
     */
    default byte[] generateImage(String prompt) {
        throw new LlmProviderException(LlmFailureType.REJECTED);
    }
}
