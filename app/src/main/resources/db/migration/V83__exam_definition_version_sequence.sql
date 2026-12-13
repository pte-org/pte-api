-- Matrix version numbers count up in one line for the platform and one per organisation; they used to restart for
-- every code. Existing matrices are renumbered in the order they were created. Snapshots and sessions find a matrix by
-- its public id, so the number they recorded at the time is left as it was.
WITH numbered AS (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY tenant_id ORDER BY created_at, id) AS number
    FROM exam_definitions
)
UPDATE exam_definitions definition
SET version = numbered.number
FROM numbered
WHERE numbered.id = definition.id AND definition.version <> numbered.number;

CREATE UNIQUE INDEX ux_exam_definitions_platform_version ON exam_definitions (version) WHERE tenant_id IS NULL;
CREATE UNIQUE INDEX ux_exam_definitions_tenant_version ON exam_definitions (tenant_id, version)
    WHERE tenant_id IS NOT NULL;
