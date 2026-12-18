-- Score formulas round only half up (the default) or half down. Every value of the dropped kinds (HALF_EVEN, FLOOR,
-- CEILING) becomes HALF_UP wherever it is stored: skill score formulas, item rounding in rubric versions, and the
-- rounding named in published report snapshots.
--
-- V80 and V32 make ACTIVE and RETIRED versions immutable, so their update triggers are off while the values change.
ALTER TABLE skill_score_formulas DISABLE TRIGGER trg_skill_score_formulas_guard_update;

UPDATE skill_score_formulas SET rounding = 'HALF_UP'
 WHERE rounding IN ('HALF_EVEN', 'FLOOR', 'CEILING');

ALTER TABLE skill_score_formulas ENABLE TRIGGER trg_skill_score_formulas_guard_update;

ALTER TABLE skill_score_formulas DROP CONSTRAINT skill_score_formulas_rounding_check;
ALTER TABLE skill_score_formulas ADD CONSTRAINT skill_score_formulas_rounding_check
    CHECK (rounding IN ('HALF_UP', 'HALF_DOWN'));

-- A rubric task type without itemRounding rounds half up, and the codec writes the key only when it differs, so the
-- dropped kinds are removed rather than rewritten.
ALTER TABLE scoring_rubric_versions DISABLE TRIGGER trg_scoring_rubric_versions_guard_update;

UPDATE scoring_rubric_versions v
   SET parameters = jsonb_set(v.parameters, '{taskTypes}', (
       SELECT jsonb_object_agg(e.k, CASE
                WHEN e.t ->> 'itemRounding' IN ('HALF_EVEN', 'FLOOR', 'CEILING')
                THEN e.t - 'itemRounding' ELSE e.t END)
         FROM jsonb_each(v.parameters -> 'taskTypes') AS e(k, t)))
 WHERE jsonb_typeof(v.parameters -> 'taskTypes') = 'object'
   AND EXISTS (SELECT 1 FROM jsonb_each(v.parameters -> 'taskTypes') AS e(k, t)
                WHERE e.t ->> 'itemRounding' IN ('HALF_EVEN', 'FLOOR', 'CEILING'));

ALTER TABLE scoring_rubric_versions ENABLE TRIGGER trg_scoring_rubric_versions_guard_update;

UPDATE exam_results
   SET report_snapshot_json = regexp_replace(report_snapshot_json,
       '"rounding":"(HALF_EVEN|FLOOR|CEILING)"', '"rounding":"HALF_UP"', 'g')
 WHERE report_snapshot_json ~ '"rounding":"(HALF_EVEN|FLOOR|CEILING)"';
