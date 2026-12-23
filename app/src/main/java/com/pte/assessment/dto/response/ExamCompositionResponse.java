package com.pte.assessment.dto.response;

import java.util.List;
import java.util.Map;

/**
 * What an exam was built to contain, recorded when its questions were drawn: the CEFR mix aimed for in percent,
 * how many questions of each level each skill was due, and where another level had to stand in. The CEFR parts
 * are empty for an exam that was not built to a mix.
 *
 * <p>{@code template} is the one this exam was built from, which may since have been replaced as the default.
 * {@code customCefrMix} is true when the centre set a mix for this exam that differs from the template's.
 */
public record ExamCompositionResponse(
        Map<String, Integer> cefrTarget,
        Map<String, Map<String, Integer>> cefrQuotaBySkill,
        List<CefrFallback> cefrFallbacks,
        Long totalSeconds,
        Integer repeatedQuestions,
        Template template,
        boolean customCefrMix) {

    /** {@code ownedByCentre} is false for a version of the platform's default template. */
    public record Template(String name, int version, boolean ownedByCentre) {
    }

    /** A question of level {@code used} taken where a question of level {@code wanted} was due. */
    public record CefrFallback(String taskTypeKey, String wanted, String used) {
    }
}
