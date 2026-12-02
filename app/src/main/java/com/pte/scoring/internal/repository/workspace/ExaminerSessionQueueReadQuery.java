package com.pte.scoring.internal.repository.workspace;

import com.pte.scoring.dto.response.ExaminerSessionQueueItemResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static com.pte.scoring.internal.repository.workspace.ExaminerAssignmentScoresCte.CTE_SQL;
import static com.pte.scoring.internal.repository.workspace.NativeColumnValues.toInstant;
import static com.pte.scoring.internal.repository.workspace.NativeColumnValues.toLong;
import static com.pte.scoring.internal.repository.workspace.NativeColumnValues.toUUID;

/** The Examiner queue grouped by exam session, over the same CTE as the attempt queue so both always agree. */
public class ExaminerSessionQueueReadQuery {

    private final EntityManager entityManager;

    public ExaminerSessionQueueReadQuery(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * A status other than ALL keeps the sessions holding at least one assignment in that status, so no waiting work is
     * hidden; the counts of a kept session still cover all of its statuses. The date range and the search narrow the
     * assignments being counted.
     */
    public Page<ExaminerSessionQueueItemResponse> findSessions(
            UUID tenantId, UUID examinerPublicId, String status, String search, String sort,
            Instant fromDate, Instant toDate, Pageable pageable) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("tenantId", tenantId);
        parameters.put("examinerPublicId", examinerPublicId);

        StringBuilder whereClause = new StringBuilder(" WHERE 1=1");
        if (search != null && !search.isBlank()) {
            whereClause.append(" AND (session_name ILIKE :searchPattern"
                    + " OR CAST(session_public_id AS text) ILIKE :searchPattern)");
            parameters.put("searchPattern", "%" + search.trim() + "%");
        }
        if (fromDate != null) {
            whereClause.append(" AND assigned_at >= :fromDate");
            parameters.put("fromDate", fromDate);
        }
        if (toDate != null) {
            whereClause.append(" AND assigned_at < :toDate");
            parameters.put("toDate", toDate);
        }

        String groupClause = " GROUP BY session_public_id";
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            groupClause += " HAVING COUNT(CASE WHEN status = :status THEN 1 END) > 0";
            parameters.put("status", status.trim().toUpperCase(Locale.ROOT));
        }

        String direction = "ASSIGNED_ASC".equalsIgnoreCase(sort) ? "ASC" : "DESC";
        String selectSql = CTE_SQL + """
                SELECT
                    session_public_id,
                    MIN(assigned_at) AS first_assigned_at,
                    COUNT(*) AS attempt_count,
                    COUNT(CASE WHEN status = 'PENDING' THEN 1 END) AS pending_count,
                    COUNT(CASE WHEN status = 'IN_PROGRESS' THEN 1 END) AS in_progress_count,
                    COUNT(CASE WHEN status = 'COMPLETED' THEN 1 END) AS completed_count,
                    COALESCE(SUM(eligible_answer_count), 0) AS eligible_answer_total,
                    COALESCE(SUM(saved_answer_count), 0) AS saved_answer_total,
                    MAX(session_name) AS session_name,
                    CASE
                        WHEN COUNT(blocking_reason) = COUNT(*) AND MIN(blocking_reason) = MAX(blocking_reason)
                            THEN MIN(blocking_reason)
                    END AS shared_blocking_reason
                FROM assignment_scores
                """ + whereClause + groupClause
                + " ORDER BY MIN(assigned_at) " + direction + ", session_public_id " + direction
                + " LIMIT :limit OFFSET :offset";

        String countSql = CTE_SQL + " SELECT COUNT(*) FROM (SELECT session_public_id FROM assignment_scores"
                + whereClause + groupClause + ") grouped_sessions";

        Query selectQuery = bind(entityManager.createNativeQuery(selectSql), parameters)
                .setParameter("limit", pageable.getPageSize())
                .setParameter("offset", pageable.getOffset());

        @SuppressWarnings("unchecked")
        List<Object[]> rows = selectQuery.getResultList();
        long total = toLong(bind(entityManager.createNativeQuery(countSql), parameters).getSingleResult());

        return new PageImpl<>(rows.stream().map(ExaminerSessionQueueReadQuery::mapRow).toList(), pageable, total);
    }

    private static Query bind(Query query, Map<String, Object> parameters) {
        parameters.forEach(query::setParameter);
        return query;
    }

    private static ExaminerSessionQueueItemResponse mapRow(Object[] row) {
        return new ExaminerSessionQueueItemResponse(
                toUUID(row[0]),
                (String) row[8],
                toInstant(row[1]),
                toLong(row[2]),
                toLong(row[3]),
                toLong(row[4]),
                toLong(row[5]),
                toLong(row[6]),
                toLong(row[7]),
                row[9] != null ? row[9].toString() : null);
    }
}
