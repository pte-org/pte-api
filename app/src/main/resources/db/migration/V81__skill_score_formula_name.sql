-- A name for each skill score formula version, so that versions with near-identical formulas can be told apart.
--
-- V80 makes ACTIVE and RETIRED rows immutable, so its update trigger is off while the existing rows get a name.
ALTER TABLE skill_score_formulas ADD COLUMN name VARCHAR(150);

ALTER TABLE skill_score_formulas DISABLE TRIGGER trg_skill_score_formulas_guard_update;

UPDATE skill_score_formulas
SET name = CASE WHEN version_no = 1 THEN 'Công thức PTE chuẩn' ELSE 'Công thức v' || version_no END;

ALTER TABLE skill_score_formulas ENABLE TRIGGER trg_skill_score_formulas_guard_update;

ALTER TABLE skill_score_formulas ALTER COLUMN name SET NOT NULL;
ALTER TABLE skill_score_formulas
    ADD CONSTRAINT skill_score_formulas_name_check CHECK (length(btrim(name)) > 0);
