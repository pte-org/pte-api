"""Seed spoken answers for local AI scoring tests (Windows, local stack only).

The voice comes from the Windows text-to-speech engine (16 kHz, 16-bit mono WAV, the format Azure
expects). Each file goes through the same path as the exam client: a student requests a signed
upload from /api/v1/objects, uploads to Cloudinary, then completes it.

Exam session AI-SCORE-TEST:
  student.ui.1  Read Aloud: the whole passage. Describe Image: the reference answer.
  student.ui.2  Read Aloud: half the passage.  Describe Image: an off-topic answer.

Practice for PRACTICE_STUDENT: sessions "AI Scoring Test - READ_ALOUD" and
"AI Scoring Test - DESCRIBE_IMAGE", each with a GOOD and a WEAK answer like the exam ones. Their
files are then handed to that student and bound to the practice item, so playback works too.

Run after seed-local-ai-scoring-test.sql. Re-running replaces these answers. The files are uploaded
as PTE_UPLOAD_STUDENT (default student1.e2e, a student of the same centre) whose local password is
read from PTE_LOCAL_PASSWORD.

  PTE_LOCAL_PASSWORD=... python -I scripts/seed/seed-local-speaking-audio.py
"""
import json
import os
import subprocess
import sys
import tempfile
import urllib.request
import uuid

API = os.environ.get("PTE_API_URL", "http://localhost:8091")
SESSION_CODE = "AI-SCORE-TEST"
# Any student of the session's centre may upload: scoring only checks that the file belongs to that centre.
UPLOADER = os.environ.get("PTE_UPLOAD_STUDENT", "student1.e2e@test.local")
PRACTICE_STUDENT = os.environ.get("PTE_PRACTICE_STUDENT", "quangbap1711@gmail.com")
PSQL = ["docker", "exec", "-i", "pte-postgres", "psql", "-U", "pte-db", "-d", "pte", "-At", "-q", "-v",
        "ON_ERROR_STOP=1"]
OFF_TOPIC = ("I would like to talk about my weekend. On Saturday I played football with my friends "
             "and then we had pizza at a small restaurant near the park. It was a lot of fun.")
COPY_ROW = """
CREATE FUNCTION pg_temp.copy_row(table_name regclass, source_id bigint, patch jsonb)
RETURNS bigint LANGUAGE plpgsql AS $$
DECLARE columns_sql text; result_id bigint;
BEGIN
    SELECT string_agg(quote_ident(attname), ',' ORDER BY attnum) INTO columns_sql
    FROM pg_attribute WHERE attrelid = table_name AND attnum > 0
      AND NOT attisdropped AND attname <> 'id' AND attgenerated = '';
    EXECUTE format(
      'INSERT INTO %s (%s) SELECT %s FROM jsonb_populate_record(NULL::%s,
       (SELECT to_jsonb(s) FROM %s s WHERE id=$1) || $2) RETURNING id',
      table_name, columns_sql, columns_sql, table_name, table_name)
    INTO STRICT result_id USING source_id,
      jsonb_build_object('public_id',gen_random_uuid(),'created_at',now(),
                         'updated_at',now(),'deleted',false) || patch;
    RETURN result_id;
END $$;
"""


def sql(statement):
    return subprocess.run(PSQL, input=statement, capture_output=True, text=True, check=True).stdout.strip()


def literal(text):
    return "'" + text.replace("'", "''") + "'"


def first_item(task):
    row = sql(f"""
        SELECT i.public_id, i.order_index, coalesce(i.prompt_text,''), coalesce(i.reference_answer_text,'')
        FROM exam_version_items i JOIN exam_versions v ON v.id=i.exam_version_id
        JOIN exam_sessions s ON s.exam_version_public_id=v.public_id
        WHERE s.session_code='{SESSION_CODE}' AND i.pte_task_type='{task}'
        ORDER BY i.order_index LIMIT 1;""")
    public_id, order_index, prompt, reference = row.split("|", 3)
    return {"id": public_id, "order": int(order_index), "prompt": prompt, "reference": reference}


def speak(text, path):
    script = ("Add-Type -AssemblyName System.Speech;"
              "$s=New-Object System.Speech.Synthesis.SpeechSynthesizer;"
              "$f=New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000,"
              "[System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen,"
              "[System.Speech.AudioFormat.AudioChannel]::Mono);"
              "$s.SetOutputToWaveFile($env:TTS_OUT,$f);$s.Speak($env:TTS_TEXT);$s.Dispose()")
    env = dict(os.environ, TTS_OUT=path, TTS_TEXT=text)
    subprocess.run(["powershell", "-NoProfile", "-Command", script], env=env, check=True)


def call(method, url, body=None, token=None, raw=None, content_type="application/json"):
    data = raw if raw is not None else (json.dumps(body).encode() if body is not None else None)
    request = urllib.request.Request(url, data=data, method=method)
    request.add_header("Content-Type", content_type)
    if token:
        request.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.loads(response.read() or b"null")


def multipart(fields, file_bytes):
    boundary = uuid.uuid4().hex
    parts = []
    for name, value in fields.items():
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode())
    parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="answer.wav"\r\n'
                 f'Content-Type: audio/wav\r\n\r\n'.encode() + file_bytes + b"\r\n")
    parts.append(f"--{boundary}--\r\n".encode())
    return b"".join(parts), "multipart/form-data; boundary=" + boundary


def record(token, folder, text):
    """Speaks the text and uploads it; returns the media id and the duration in seconds."""
    path = os.path.join(folder, f"{uuid.uuid4().hex}.wav")
    speak(text, path)
    audio = open(path, "rb").read()
    signed = call("POST", API + "/api/v1/objects", {"contentType": "audio/wav",
                  "assetKind": "STUDENT_RESPONSE_AUDIO", "sizeBytes": len(audio)}, token)["data"]
    body, content_type = multipart({"api_key": signed["apiKey"], "timestamp": signed["timestamp"],
                                    "signature": signed["signature"], "folder": signed["folder"],
                                    "public_id": str(signed["mediaPublicId"])}, audio)
    stored = call("POST", signed["uploadUrl"], raw=body, content_type=content_type)
    duration = max(1, round(stored.get("duration") or 1))
    call("POST", f"{API}/api/v1/objects/{signed['mediaPublicId']}/complete", {
        "publicId": stored["public_id"], "assetId": stored["asset_id"], "secureUrl": stored["secure_url"],
        "resourceType": stored["resource_type"], "format": stored.get("format"), "bytes": stored["bytes"],
        "durationSeconds": duration, "version": stored["version"], "signature": stored["signature"]}, token)
    return signed["mediaPublicId"], duration


def replace_exam_answer(student, task, item, media_id):
    # Also drops a recording the SQL seed copied from another session for the same task type, and the scores of
    # the replaced answers so no score is left pointing at an answer that is gone.
    sql(f"""
        DELETE FROM answer_evaluations e USING attempt_answers aa, exam_attempts a, users u, exam_version_items i
          WHERE e.answer_public_id=aa.public_id AND aa.attempt_id=a.id AND u.public_id=a.student_public_id
            AND u.username={literal(student)}
            AND a.session_public_id=(SELECT public_id FROM exam_sessions WHERE session_code='{SESSION_CODE}')
            AND i.public_id=aa.item_public_id AND i.pte_task_type='{task}';
        DELETE FROM attempt_answers aa USING exam_attempts a, users u, exam_version_items i
          WHERE aa.attempt_id=a.id AND u.public_id=a.student_public_id AND u.username={literal(student)}
            AND a.session_public_id=(SELECT public_id FROM exam_sessions WHERE session_code='{SESSION_CODE}')
            AND i.public_id=aa.item_public_id AND i.pte_task_type='{task}';
        INSERT INTO attempt_answers(public_id,created_at,updated_at,deleted,expired,
          item_order_index,item_public_id,payload,status,attempt_id)
        SELECT gen_random_uuid(),now(),now(),false,false,{item["order"]},'{item["id"]}','{media_id}',
               'SUBMITTED',a.id
        FROM exam_attempts a JOIN users u ON u.public_id=a.student_public_id
        WHERE u.username={literal(student)}
          AND a.session_public_id=(SELECT public_id FROM exam_sessions WHERE session_code='{SESSION_CODE}');""")


def practice_session(task):
    """Creates the practice session with two empty responses (GOOD, WEAK); returns their ids."""
    title = literal("AI Scoring Test - " + task)
    rows = sql(COPY_ROW + f"""
        DO $$
        DECLARE student uuid; tenant uuid; template bigint; template_response bigint; item record;
                practice_id bigint; k int := 0; quality text;
        BEGIN
          SELECT public_id INTO STRICT student FROM users WHERE username={literal(PRACTICE_STUDENT)};
          SELECT tenant_id INTO STRICT tenant FROM exam_sessions WHERE session_code='{SESSION_CODE}';
          DELETE FROM practice_responses WHERE practice_session_id IN
            (SELECT id FROM practice_sessions WHERE student_public_id=student AND title={title});
          DELETE FROM practice_sessions WHERE student_public_id=student AND title={title};
          SELECT id INTO STRICT template FROM practice_sessions
            WHERE kind='TASK' AND status='COMPLETED' ORDER BY id LIMIT 1;
          SELECT max(id) INTO STRICT template_response FROM practice_responses WHERE task_code='{task}';
          SELECT i.* INTO STRICT item FROM exam_version_items i JOIN exam_versions v ON v.id=i.exam_version_id
            JOIN exam_sessions s ON s.exam_version_public_id=v.public_id
            WHERE s.session_code='{SESSION_CODE}' AND i.pte_task_type='{task}' ORDER BY i.order_index LIMIT 1;
          practice_id := pg_temp.copy_row('practice_sessions',template,jsonb_build_object(
            'student_public_id',student,'tenant_id',tenant,'title',{title},
            'kind','TASK','status','COMPLETED','selected_task_types','{task}','question_count',2,
            'skill_code',NULL,'mock_test_id',NULL,'timing_mode','UNTIMED',
            'start_idempotency_key','ai-score-test-'||gen_random_uuid(),'start_request_hash',md5('{task}'),
            'started_at',now()-interval '1 hour','completed_at',now()-interval '30 minutes',
            'last_activity_at',now()-interval '30 minutes','deadline_at',now()+interval '1 day',
            'discarded_at',NULL,'version',0));
          FOREACH quality IN ARRAY ARRAY['GOOD','WEAK'] LOOP
            PERFORM pg_temp.copy_row('practice_responses',template_response,jsonb_build_object(
              'practice_session_id',practice_id,'order_index',k,
              'display_name','AI test '||quality||' - {task}',
              'prompt_text',item.prompt_text,'reference_answer_text',item.reference_answer_text,
              'correct_answer_text',item.correct_answer_text,'image_prompt_ref',item.image_prompt_ref,
              'audio_prompt_ref',item.audio_prompt_ref,'source_question_public_id',item.source_question_public_id,
              'saved_payload',NULL,'status','ANSWERED','answered_at',now()-interval '40 minutes',
              'skipped_at',NULL,'scoring_status','NONE','scoring_attempts',0,'scoring_redispatch_count',0,
              'scoring_dispatch_token',NULL,'scoring_dispatched_at',NULL,'scoring_failure_code',NULL,
              'scoring_requested_at',NULL,'ai_score',NULL,'ai_score_status',NULL,'ai_feedback',NULL,
              'ai_detail_json',NULL,'ai_sub_scores_json',NULL,'ai_transcript',NULL,'ai_model',NULL,
              'ai_provider',NULL,'ai_provider_version',NULL,'ai_result_hash',NULL,'ai_scored_at',NULL,
              'objective_score',NULL,'objective_evaluated_at',NULL,'feedback_language',NULL,'version',0));
            k := k+1;
          END LOOP;
        END $$;
        SELECT s.public_id, r.public_id FROM practice_sessions s
          JOIN practice_responses r ON r.practice_session_id=s.id
          JOIN users u ON u.public_id=s.student_public_id
          WHERE u.username={literal(PRACTICE_STUDENT)} AND s.title={title} ORDER BY r.order_index;""")
    return [row.split("|") for row in rows.splitlines()]


def bind_practice_answer(session_id, response_id, media_id, duration):
    """Hands the file to the practice student, binds it to the item, and saves it as the answer."""
    sql(f"""
        UPDATE media_objects SET owner_public_id=(SELECT public_id FROM users
                                                  WHERE username={literal(PRACTICE_STUDENT)}),
               practice_session_public_id='{session_id}', practice_item_public_id='{response_id}',
               purpose='PRACTICE_RESPONSE_AUDIO', updated_at=now()
          WHERE public_id='{media_id}';
        UPDATE practice_responses SET saved_payload=
               jsonb_build_object('mediaPublicId','{media_id}','durationSeconds',{duration})::text
          WHERE public_id='{response_id}';""")


def main():
    password = os.environ.get("PTE_LOCAL_PASSWORD")
    if not password:
        sys.exit("Set PTE_LOCAL_PASSWORD to the local student password.")
    read_aloud, describe = first_item("READ_ALOUD"), first_item("DESCRIBE_IMAGE")
    words = read_aloud["prompt"].split()
    texts = {"READ_ALOUD": {"GOOD": read_aloud["prompt"], "WEAK": " ".join(words[:len(words) // 2])},
             "DESCRIBE_IMAGE": {"GOOD": describe["reference"], "WEAK": OFF_TOPIC}}
    items = {"READ_ALOUD": read_aloud, "DESCRIBE_IMAGE": describe}
    token = call("POST", API + "/api/v1/auth/login",
                 {"username": UPLOADER, "password": password})["data"]["accessToken"]
    with tempfile.TemporaryDirectory() as folder:
        for student, quality in (("student.ui.1@test.local", "GOOD"), ("student.ui.2@test.local", "WEAK")):
            for task in texts:
                media_id, _ = record(token, folder, texts[task][quality])
                replace_exam_answer(student, task, items[task], media_id)
                print(f"exam {student} {task} -> media {media_id}")
        for task in texts:
            for (session_id, response_id), quality in zip(practice_session(task), ("GOOD", "WEAK")):
                media_id, duration = record(token, folder, texts[task][quality])
                bind_practice_answer(session_id, response_id, media_id, duration)
                print(f"practice {PRACTICE_STUDENT} {task} {quality} -> media {media_id}")


if __name__ == "__main__":
    main()
