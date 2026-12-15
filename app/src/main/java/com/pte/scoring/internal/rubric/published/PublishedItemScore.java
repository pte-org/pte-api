package com.pte.scoring.internal.rubric.published;

/** The score of one sample answer; {@code gate} is the trait whose 0 zeroed it, null when the formula was used. */
public record PublishedItemScore(String taskType, int itemScore, String gate) {
}
