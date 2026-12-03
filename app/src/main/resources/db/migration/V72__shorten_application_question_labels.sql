-- The seeded screening questions of V71 were written as full sentences; on the form they read better as short
-- labels. The second one also overlapped the organization type chosen above it, so it now asks for the main
-- training program instead. A question is only rewritten while it still has its seeded wording, so anything a
-- platform admin already edited is left alone.

UPDATE application_questions SET prompt_vi = 'Năm thành lập', prompt_en = 'Year founded', updated_at = now()
WHERE prompt_en = 'What year was your organization founded?';

UPDATE application_questions
SET prompt_vi = 'Chương trình đào tạo chính (VD: PTE, IELTS)', prompt_en = 'Main training program (e.g. PTE, IELTS)',
    updated_at = now()
WHERE prompt_en = 'What is your organization''s main field of activity? (for example: test-prep center, school, training company)';

UPDATE application_questions SET prompt_vi = 'Số học viên hiện tại', prompt_en = 'Current number of learners', updated_at = now()
WHERE prompt_en = 'Roughly how many learners does your organization have today?';

UPDATE application_questions SET prompt_vi = 'Mục đích sử dụng nền tảng', prompt_en = 'How you plan to use the platform', updated_at = now()
WHERE prompt_en = 'What do you plan to use the platform for?';

UPDATE application_questions SET prompt_vi = 'Vai trò của bạn', prompt_en = 'Your role', updated_at = now()
WHERE prompt_en = 'What is your role in the organization?';

UPDATE application_questions SET prompt_vi = 'Website hoặc trang mạng xã hội', prompt_en = 'Website or social media page', updated_at = now()
WHERE prompt_en = 'Does your organization have a website or social media page? Please share the link.';

-- Short answers sit two to a row on the form, so the one long answer (purpose) goes after the short ones instead of
-- leaving a gap in the middle. Applies only while the two still have their seeded positions.
UPDATE application_questions SET sort_order = 4 WHERE prompt_en = 'Your role' AND sort_order = 5;
UPDATE application_questions SET sort_order = 5 WHERE prompt_en = 'How you plan to use the platform' AND sort_order = 4;
