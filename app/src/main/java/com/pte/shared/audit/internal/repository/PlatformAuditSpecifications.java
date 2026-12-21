package com.pte.shared.audit.internal.repository;

import com.pte.shared.audit.domain.AuditLog;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Builds the platform audit filter from only the values that are set. A static JPQL query with
 * {@code (:param is null or ...)} sends untyped nulls to PostgreSQL, which then fails to infer their type
 * ({@code lower(bytea)}, "could not determine data type of parameter"); adding a predicate per present
 * filter never binds a null.
 */
public final class PlatformAuditSpecifications {

    private static final String WILDCARD = "%";

    private PlatformAuditSpecifications() {
    }

    /** All arguments are optional; blank strings must already be normalized to null and search lower-cased. */
    public static Specification<AuditLog> platformRows(String aggregateType, String aggregateId, UUID actorId,
            String search, Instant createdFrom, Instant createdTo) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.isNull(root.get("tenantId")));
            if (aggregateId != null) {
                predicates.add(builder.equal(root.get("aggregateId"), aggregateId));
            }
            if (actorId != null) {
                predicates.add(builder.equal(root.get("actorUserId"), actorId));
            }
            addCommonFilters(predicates, root, builder, aggregateType, search, createdFrom, createdTo);
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * The rows of one tenant, with the same optional filters as the platform list. The tenant is required: a null
     * would otherwise match nothing here, while a derived query would match the platform rows.
     */
    public static Specification<AuditLog> tenantRows(UUID tenantId, String aggregateType, String search,
            Instant createdFrom, Instant createdTo) {
        Objects.requireNonNull(tenantId, "tenantId");
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.equal(root.get("tenantId"), tenantId));
            addCommonFilters(predicates, root, builder, aggregateType, search, createdFrom, createdTo);
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addCommonFilters(List<Predicate> predicates, Root<AuditLog> root, CriteriaBuilder builder,
            String aggregateType, String search, Instant createdFrom, Instant createdTo) {
        if (aggregateType != null) {
            predicates.add(builder.equal(root.get("aggregateType"), aggregateType));
        }
        if (search != null) {
            String pattern = WILDCARD + search + WILDCARD;
            predicates.add(builder.or(
                    builder.like(builder.lower(root.get("aggregateType")), pattern),
                    builder.like(builder.lower(root.get("resourceName")), pattern),
                    builder.like(builder.lower(root.get("resourceCode")), pattern),
                    builder.like(builder.lower(root.get("action")), pattern),
                    builder.like(builder.lower(root.get("summary")), pattern)));
        }
        if (createdFrom != null) {
            predicates.add(builder.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
        }
        if (createdTo != null) {
            predicates.add(builder.lessThan(root.get("createdAt"), createdTo));
        }
    }
}
