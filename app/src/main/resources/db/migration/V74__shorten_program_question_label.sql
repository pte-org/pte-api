-- The example in the label ("(VD: PTE, IELTS)") made this label the only long one on the form. The label now reads like
-- the others; it is rewritten only while it still has its seeded wording, so an admin's own wording is left alone.

UPDATE application_questions
SET prompt_vi = 'Chương trình đào tạo chính', prompt_en = 'Main training program', updated_at = now()
WHERE prompt_en = 'Main training program (e.g. PTE, IELTS)';
