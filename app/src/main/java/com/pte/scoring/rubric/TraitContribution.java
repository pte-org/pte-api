package com.pte.scoring.rubric;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** One trait's share of an item score: the points achieved out of its maximum. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TraitContribution(String key, int achieved, int max) {
}
