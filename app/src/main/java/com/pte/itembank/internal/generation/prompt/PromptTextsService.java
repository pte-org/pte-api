package com.pte.itembank.internal.generation.prompt;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.PromptTexts;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.domain.AiPromptStatus;
import com.pte.itembank.internal.generation.domain.AiPromptVersion;
import com.pte.itembank.internal.generation.prompt.version.PromptLocks;
import com.pte.itembank.internal.generation.repository.AiPromptVersionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Reads the chatbot's and the AI scorers' prompts in use, and first stores the chatbot's for the chat module. */
@Service
public class PromptTextsService implements PromptTexts {

    private static final String PARAGRAPH_BREAK = "\\n\\s*\\n";
    private static final String SLUG_NOISE = "[^a-z0-9]+";
    /** A session stays on its pinned version after a newer one is activated, so a retired version still resolves. */
    private static final Set<AiPromptStatus> PINNABLE = Set.of(AiPromptStatus.ACTIVE, AiPromptStatus.RETIRED);

    private final AiPromptVersionRepository versions;
    private final PromptContentCodec codec;
    private final Clock clock;

    public PromptTextsService(AiPromptVersionRepository versions, PromptContentCodec codec, Clock clock) {
        this.versions = versions;
        this.codec = codec;
        this.clock = clock;
    }

    @Override
    public Optional<String> activeText(String category, String key) {
        return active(category, key).map(ActivePrompt::text);
    }

    @Override
    public Optional<ActivePrompt> active(String category, String key) {
        return kindOf(category).flatMap(kind -> versions.findByKindAndPromptKeyAndStatus(kind, key,
                        AiPromptStatus.ACTIVE))
                .map(version -> new ActivePrompt(PromptTextAssembler.assembleWithoutTitle(
                        codec.read(version.getContent())), version.getVersionNo(), version.getPublicId()));
    }

    @Override
    public Optional<ActivePrompt> active(String category, String key, List<PromptDocument.Section> lockedSections) {
        Optional<AiPromptKind> kind = kindOf(category);
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        return versions.findByKindAndPromptKeyAndStatus(kind.get(), key, AiPromptStatus.ACTIVE)
                .map(version -> assembled(kind.get(), key, version, lockedSections));
    }

    @Override
    public Optional<ActivePrompt> version(String category, String key, UUID versionPublicId,
                                          List<PromptDocument.Section> lockedSections) {
        Optional<AiPromptKind> kind = kindOf(category);
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        return versions.findByPublicId(versionPublicId)
                .filter(version -> version.getKind() == kind.get() && key.equals(version.getPromptKey()))
                .filter(version -> PINNABLE.contains(version.getStatus()))
                .map(version -> assembled(kind.get(), key, version, lockedSections));
    }

    /** {@code version} as sent: locked sections from {@code lockedSections}, the administrator's sections binding. */
    private ActivePrompt assembled(AiPromptKind kind, String key, AiPromptVersion version,
                                   List<PromptDocument.Section> lockedSections) {
        List<String> locked = PromptLocks.lockedSectionIds(kind, key);
        PromptContent stored = codec.read(version.getContent());
        Set<String> edited = editedSections(kind, key, stored, locked);
        List<PromptContent.Section> sections = AdminPromptPrecedence.apply(stored.sections().stream()
                .map(section -> replaced(section, locked, lockedSections)).toList(), edited);
        PromptContent sent = new PromptContent(stored.title(), stored.intro(), sections);
        return new ActivePrompt(PromptTextAssembler.assembleWithoutTitle(sent), version.getVersionNo(),
                version.getPublicId(), AdminPromptPrecedence.instructions(stored.sections(), edited));
    }

    /**
     * The editable sections whose text differs from the seeded first version of this prompt: what an administrator
     * wrote. A prompt with no first version on record has none, so nothing is marked as the administrator's.
     */
    private Set<String> editedSections(AiPromptKind kind, String key, PromptContent stored, List<String> locked) {
        Optional<PromptContent> seeded = versions.findByKindAndPromptKeyOrderByVersionNoDesc(kind, key).stream()
                .filter(version -> version.getVersionNo() == 1).findFirst().map(version -> codec.read(version.getContent()));
        if (seeded.isEmpty()) {
            return Set.of();
        }
        return stored.sections().stream()
                .filter(section -> !locked.contains(section.id()))
                .filter(section -> seeded.get().sections().stream().noneMatch(section::equals))
                .map(PromptContent.Section::id)
                .collect(Collectors.toSet());
    }

    /** A locked section takes the caller's blocks, written as the seeder writes them; its stored title stays. */
    private static PromptContent.Section replaced(PromptContent.Section section, List<String> locked,
                                                  List<PromptDocument.Section> lockedSections) {
        if (!locked.contains(section.id())) {
            return section;
        }
        return lockedSections.stream().filter(candidate -> candidate.id().equals(section.id())).findFirst()
                .map(PromptSeeder::sentToModel)
                .map(model -> new PromptContent.Section(section.id(), section.title(), model.blocks()))
                .orElse(section);
    }

    @Override
    public void seedIfMissing(String category, String key, String title, List<Part> parts) {
        AiPromptKind kind = kindOf(category).orElseThrow(() -> new IllegalArgumentException(category));
        if (versions.existsByKindAndPromptKey(kind, key)) {
            return;
        }
        List<Block> intro = new ArrayList<>();
        List<PromptContent.Section> sections = new ArrayList<>();
        for (Part part : parts) {
            List<Block> blocks = Arrays.stream(part.text().strip().split(PARAGRAPH_BREAK)).map(String::strip)
                    .filter(paragraph -> !paragraph.isEmpty()).map(paragraph -> Block.text("", paragraph)).toList();
            if (part.title() == null || part.title().isBlank()) {
                intro.addAll(blocks);
            } else {
                sections.add(new PromptContent.Section(slug(part.title()), part.title().strip(), blocks));
            }
        }
        PromptContent content = new PromptContent(title, intro, sections);
        try {
            versions.save(AiPromptVersion.seeded(kind, key, codec.write(content), codec.hash(content),
                    clock.instant()));
        } catch (DataIntegrityViolationException seededByAnotherInstance) {
            // Another instance stored the same prompt first, which is just as good.
        }
    }

    private static Optional<AiPromptKind> kindOf(String category) {
        if (CHATBOT_CATEGORY.equals(category)) {
            return Optional.of(AiPromptKind.CHATBOT);
        }
        return SCORING_CATEGORY.equals(category) ? Optional.of(AiPromptKind.SCORER) : Optional.empty();
    }

    private static String slug(String title) {
        return title.toLowerCase(Locale.ROOT).replaceAll(SLUG_NOISE, "-").replaceAll("^-|-$", "");
    }
}
