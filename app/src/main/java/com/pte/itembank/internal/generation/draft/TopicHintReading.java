package com.pte.itembank.internal.generation.draft;

/** How the writer read the topic hint, as it says in its reply. */
public enum TopicHintReading {
    /** It wrote about the topic hint as given, or there was none. */
    AS_GIVEN,
    /** The hint was no clear subject; it wrote about the closest subject the hint suggests ("haha": laughter). */
    RELATED,
    /** The hint suggested no subject at all; it chose the topic itself. */
    NONE
}
