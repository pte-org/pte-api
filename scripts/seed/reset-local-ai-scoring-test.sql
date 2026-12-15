-- Puts the AI scoring fixtures (seed-local-ai-scoring-test.sql) back to "submitted, not scored", so a changed
-- rubric or scoring prompt can be tried again. Local DB only; touches nothing outside the fixtures.
-- Run: docker exec -i pte-postgres psql -U pte-db -d pte < scripts/seed/reset-local-ai-scoring-test.sql
\set ON_ERROR_STOP on
BEGIN;

-- Exam: drop every AI/examiner evaluation, assignment and result; reopen grading.
WITH s AS (SELECT public_id FROM exam_sessions WHERE session_code='AI-SCORE-TEST')
DELETE FROM answer_evaluations WHERE session_public_id IN (SELECT public_id FROM s);
WITH s AS (SELECT public_id FROM exam_sessions WHERE session_code='AI-SCORE-TEST')
DELETE FROM grading_assignments WHERE session_public_id IN (SELECT public_id FROM s);
-- The session is pinned to the scoring prompt versions it was first scored with; drop the pins so the next
-- scoring takes the versions in use now.
WITH s AS (SELECT public_id FROM exam_sessions WHERE session_code='AI-SCORE-TEST')
DELETE FROM exam_session_prompt_pins WHERE session_public_id IN (SELECT public_id FROM s);
WITH s AS (SELECT public_id FROM exam_sessions WHERE session_code='AI-SCORE-TEST')
DELETE FROM exam_results WHERE session_public_id IN (SELECT public_id FROM s);
UPDATE attempt_answers SET status='SUBMITTED', selected_evaluation_public_id=NULL, selected_score_source=NULL,
       selected_score_source_at=NULL, selected_score_source_by=NULL, updated_at=now()
WHERE attempt_id IN (SELECT a.id FROM exam_attempts a JOIN exam_sessions s ON s.public_id=a.session_public_id
                     WHERE s.session_code='AI-SCORE-TEST');
UPDATE exam_sessions SET grading_status=NULL, grading_marking_mode=NULL, grading_frozen_at=NULL,
       grading_frozen_by_public_id=NULL, grading_completed_at=NULL, grading_preview_version=NULL,
       publication_locked_at=NULL, publication_public_id=NULL, updated_at=now()
WHERE session_code='AI-SCORE-TEST';

-- The exam scores with the rubric version pinned on its definition, not the ACTIVE one; re-pin it to the ACTIVE
-- version so an activated rubric change is what the next scoring uses (practice always uses the ACTIVE version).
-- Local only: the definition is shared with the other local sessions built from it.
UPDATE exam_definitions d SET rubric_version_public_id =
         (SELECT public_id FROM scoring_rubric_versions WHERE status='ACTIVE' AND NOT deleted), updated_at=now()
WHERE d.public_id IN (SELECT v.exam_definition_public_id FROM exam_sessions s
                      JOIN exam_versions v ON v.public_id=s.exam_version_public_id
                      WHERE s.session_code='AI-SCORE-TEST');
-- A rubric pinned on the session itself (V87) wins over the definition's, so re-pin that one as well.
UPDATE exam_sessions SET rubric_version_public_id =
         (SELECT public_id FROM scoring_rubric_versions WHERE status='ACTIVE' AND NOT deleted)
WHERE session_code='AI-SCORE-TEST';

-- Practice: answers stay, scores go.
UPDATE practice_responses SET scoring_status='NONE', scoring_attempts=0, scoring_redispatch_count=0,
       scoring_dispatch_token=NULL, scoring_dispatched_at=NULL, scoring_failure_code=NULL,
       scoring_requested_at=NULL, ai_score=NULL, ai_score_status=NULL, ai_feedback=NULL, ai_detail_json=NULL,
       ai_sub_scores_json=NULL, ai_transcript=NULL, ai_model=NULL, ai_provider=NULL, ai_provider_version=NULL,
       ai_result_hash=NULL, ai_scored_at=NULL, feedback_language=NULL, updated_at=now()
WHERE practice_session_id IN (SELECT id FROM practice_sessions WHERE title LIKE 'AI Scoring Test - %');

COMMIT;
