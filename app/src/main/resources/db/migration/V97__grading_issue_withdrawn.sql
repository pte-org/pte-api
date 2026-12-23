-- An examiner may withdraw their own open grading issue, and a question holds at most one open issue at a time.
ALTER TABLE grading_issues DROP CONSTRAINT grading_issues_status_check;
ALTER TABLE grading_issues ADD CONSTRAINT grading_issues_status_check
    CHECK (status IN ('OPEN', 'RESOLVED', 'WITHDRAWN'));

CREATE UNIQUE INDEX uq_grading_issues_open_per_answer
    ON grading_issues (tenant_id, assignment_id, answer_public_id)
    WHERE status = 'OPEN' AND deleted = false;
