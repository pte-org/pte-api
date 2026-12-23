-- Three imported Re-order Paragraphs questions kept each paragraph's correct rank only in correct_answer_text
-- ("2, 3, 4, 1": the paragraph with order_index 0 belongs in place 2, ...), while the scorer reads order_index
-- itself as the correct position. This moves the ranks into order_index, in the bank and in exams already built.
-- Safe to run again: afterwards the written ranks ascend and nothing is left to move.
-- An exam item somebody has already answered is left alone, since the stored answer refers to the old positions.
BEGIN;

CREATE TEMP TABLE reorder_rank ON COMMIT DROP AS
SELECT q.id AS question_id, q.public_id, r.ordinality::int - 1 AS old_index, trim(r.rank)::int - 1 AS new_index,
       count(*) OVER (PARTITION BY q.id)::int AS size
FROM public.questions q
CROSS JOIN LATERAL unnest(string_to_array(q.correct_answer_text, ',')) WITH ORDINALITY AS r(rank, ordinality)
WHERE q.public_id IN ('aff5740c-8475-48a4-a306-3ac33f3b14ea', '948c062d-cf2c-4b37-945a-b751607e8544',
                      '228e40da-2d2b-4d56-a064-344de08be76c')
  AND q.correct_answer_text NOT IN ('1, 2, 3, 4', '1, 2, 3, 4, 5');

UPDATE public.question_options o
SET order_index = r.new_index
FROM reorder_rank r
WHERE o.question_id = r.question_id AND o.order_index = r.old_index;

UPDATE public.questions q
SET correct_answer_text = (SELECT string_agg(n::text, ', ' ORDER BY n) FROM generate_series(1, r.size) n),
    updated_at = now()
FROM (SELECT DISTINCT question_id, size FROM reorder_rank) r
WHERE q.id = r.question_id;

-- Listed last paragraph first, as the exam builder does, so the student never receives the answer order.
UPDATE public.exam_version_items i
SET options_json = fixed.options, correct_answer_text = fixed.ranks
FROM (
    SELECT item.public_id,
           json_agg(jsonb_set(e.option, '{orderIndex}', to_jsonb(r.new_index))
                    ORDER BY (r.new_index + 1) % r.size)::text AS options,
           string_agg((r.new_index + 1)::text, ', ' ORDER BY r.new_index) AS ranks
    FROM public.exam_version_items item
    CROSS JOIN LATERAL jsonb_array_elements(item.options_json::jsonb) AS e(option)
    JOIN reorder_rank r ON r.public_id = item.source_question_public_id
                       AND r.old_index = (e.option ->> 'orderIndex')::int
    WHERE item.correct_answer_text NOT IN ('1, 2, 3, 4', '1, 2, 3, 4, 5')
      AND NOT EXISTS (SELECT 1 FROM public.attempt_answers a
                      WHERE a.item_public_id = item.public_id AND a.payload IS NOT NULL AND a.payload <> '')
    GROUP BY item.public_id
) fixed
WHERE i.public_id = fixed.public_id;

COMMIT;
