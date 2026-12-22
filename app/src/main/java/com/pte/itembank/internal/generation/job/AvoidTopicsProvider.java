package com.pte.itembank.internal.generation.job;

import com.pte.itembank.internal.repository.QuestionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Provides a list of recent topics to avoid. Reads the last 20 approved AI-generated questions of the same task type
 * and extracts topics from their generation_meta: drafts nobody kept do not narrow the topics of later runs. The topic
 * asked for is never among them, so the writer is not told to avoid what it is asked to write. Topics are wrapped with
 * delimiters and sanitized before use in the prompt.
 */
@Component
public class AvoidTopicsProvider {

    private static final int RECENT_TOPICS_COUNT = 20;
    private final QuestionRepository questionRepository;

    public AvoidTopicsProvider(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    /**
     * Returns a formatted string of recent topics for the given task type.
     * Format: "<topic>theme1</topic>, <topic>theme2</topic>, ..."
     */
    public String getAvoidTopicsForTaskType(String taskTypeKey) {
        return getAvoidTopicsForTaskType(taskTypeKey, null);
    }

    /** As {@link #getAvoidTopicsForTaskType(String)}, leaving out {@code topicHint}, the topic asked for. */
    public String getAvoidTopicsForTaskType(String taskTypeKey, String topicHint) {
        String asked = comparable(topicHint);
        List<String> recentTopics = questionRepository.findRecentTopicsByTaskType(
                taskTypeKey, PageRequest.of(0, RECENT_TOPICS_COUNT)).stream()
                .filter(topic -> topic != null && !topic.isBlank())
                .filter(topic -> asked == null || !asked.equals(comparable(topic)))
                .toList();

        if (recentTopics.isEmpty()) {
            return "No prior topics recorded.";
        }

        return recentTopics.stream()
                .map(topic -> String.format("<topic>%s</topic>", TopicHintPolicy.normalize(topic)))
                .collect(Collectors.joining(", "));
    }

    /** A topic as compared with the one asked for: case and spacing aside. */
    private static String comparable(String topic) {
        return topic == null || topic.isBlank() ? null
                : topic.strip().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }
}
