-- "Vai trò của bạn" reads oddly next to a job title; the question asks for the applicant's role or position. Rewritten
-- only while it still has its seeded wording, so an admin's own wording is left alone.

UPDATE application_questions
SET prompt_vi = 'Vai trò / Chức vụ', prompt_en = 'Role / Position', updated_at = now()
WHERE prompt_en = 'Your role';
