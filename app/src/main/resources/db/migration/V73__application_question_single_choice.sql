-- A "single choice" screening question: the applicant picks one of a short list of options the admin wrote, in both
-- languages. The options live on the question as [{value, labelVi, labelEn}]; an application stores the chosen value
-- and its labels as they were, so editing the options later never changes a submitted application.

ALTER TABLE application_questions DROP CONSTRAINT ck_application_questions_type;
ALTER TABLE application_questions ADD CONSTRAINT ck_application_questions_type
    CHECK (question_type IN ('TEXT', 'LONG_TEXT', 'NUMBER', 'YEAR', 'URL', 'SINGLE_CHOICE'));

ALTER TABLE application_questions ADD COLUMN options jsonb;

-- The seeded learner count is a size band rather than an exact figure, so it becomes a choice while it still has
-- its seeded wording and type; anything an admin already changed is left alone.
UPDATE application_questions
SET question_type = 'SINGLE_CHOICE', min_value = NULL, max_value = NULL,
    prompt_vi = 'Quy mô học viên', prompt_en = 'Number of learners',
    options = '[{"value":"lt50","labelVi":"Dưới 50","labelEn":"Under 50"},
                {"value":"50-200","labelVi":"50 – 200","labelEn":"50 – 200"},
                {"value":"200-500","labelVi":"200 – 500","labelEn":"200 – 500"},
                {"value":"gt500","labelVi":"Trên 500","labelEn":"Over 500"}]'::jsonb,
    updated_at = now()
WHERE prompt_en = 'Current number of learners' AND question_type = 'NUMBER';
