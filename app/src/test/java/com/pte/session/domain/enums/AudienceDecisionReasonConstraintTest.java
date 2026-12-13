package com.pte.session.domain.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** A reason the code can store must be one the database check accepts, or preflight fails with a 500. */
class AudienceDecisionReasonConstraintTest {

    private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");
    private static final Pattern CHECK = Pattern.compile(
            "exam_registrations_reason_check\\s+CHECK\\s*\\((.*?)\\)\\s*\\)", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern VERSION = Pattern.compile("^V(\\d+)__");

    @Test
    void theLatestReasonCheckAcceptsEveryReason() throws IOException {
        String check = latestReasonCheck();

        assertThat(Arrays.stream(AudienceDecisionReason.values()).map(Enum::name))
                .allSatisfy(reason -> assertThat(check).contains("'" + reason + "'"));
    }

    private static String latestReasonCheck() throws IOException {
        String latest = null;
        for (Path file : migrationsInOrder()) {
            Matcher matcher = CHECK.matcher(Files.readString(file));
            while (matcher.find()) {
                latest = matcher.group(1);
            }
        }
        assertThat(latest).as("a migration defines exam_registrations_reason_check").isNotNull();
        return latest;
    }

    private static List<Path> migrationsInOrder() throws IOException {
        try (Stream<Path> files = Files.list(MIGRATIONS)) {
            return files.filter(file -> VERSION.matcher(file.getFileName().toString()).find())
                    .sorted(Comparator.comparingInt(AudienceDecisionReasonConstraintTest::version))
                    .toList();
        }
    }

    private static int version(Path file) {
        Matcher matcher = VERSION.matcher(file.getFileName().toString());
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
    }
}
