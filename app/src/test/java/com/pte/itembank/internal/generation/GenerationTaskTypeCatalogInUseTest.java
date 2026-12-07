package com.pte.itembank.internal.generation;

import com.pte.itembank.domain.QuestionType;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.itembank.internal.generation.job.GenerationTaskTypeCatalog;
import com.pte.itembank.internal.generation.pipeline.ItemGenerator;
import com.pte.itembank.internal.repository.QuestionTypeRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GenerationTaskTypeCatalogInUseTest {

    @Test
    void aRetiredTaskTypeIsNeitherOfferedNorAccepted() {
        ItemGenerator generator = mock(ItemGenerator.class);
        when(generator.supports(anyString())).thenReturn(true);
        QuestionTypeRepository repository = mock(QuestionTypeRepository.class);
        when(repository.findByTaskTypeKeyAndDeletedFalse(anyString())).thenAnswer(call -> {
            QuestionType type = new QuestionType();
            boolean retired = PteTaskType.REPEAT_SENTENCE.name().equals(call.getArgument(0));
            type.setActive(!retired);
            type.setLifecycleStatus(retired ? "RETIRED" : "ACTIVE");
            return Optional.of(type);
        });
        GenerationTaskTypeCatalog catalog = new GenerationTaskTypeCatalog(List.of(generator), repository);

        assertThat(catalog.supported()).extracting("taskType").doesNotContain("REPEAT_SENTENCE").contains("READ_ALOUD");
        assertThat(catalog.find("REPEAT_SENTENCE")).isEmpty();
        assertThat(catalog.find("READ_ALOUD")).contains(PteTaskType.READ_ALOUD);
    }
}
