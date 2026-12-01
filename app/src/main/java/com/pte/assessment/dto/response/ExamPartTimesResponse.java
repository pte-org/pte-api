package com.pte.assessment.dto.response;

/**
 * Times of the whole Reading and Listening parts of a template, in seconds. A null value means the template set none;
 * the exam then times that part from its items' own seconds, as before part times existed.
 */
public record ExamPartTimesResponse(Integer readingSeconds, Integer listeningSeconds) {

    public static final ExamPartTimesResponse NONE = new ExamPartTimesResponse(null, null);
}
