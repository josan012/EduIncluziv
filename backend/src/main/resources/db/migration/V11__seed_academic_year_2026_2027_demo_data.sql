-- Fictional development/demo records only. No specialist assignments are created.
INSERT INTO school_classes (id, name, academic_year, created_at, updated_at, version)
SELECT md5('eduincluziv-demo-2026-2027-' || class_name)::uuid,
       class_name,
       '2026-2027',
       CURRENT_TIMESTAMP,
       CURRENT_TIMESTAMP,
       0
FROM (
    SELECT grade || '-' || section AS class_name
    FROM generate_series(1, 12) AS grade
    CROSS JOIN (VALUES ('A'), ('B')) AS sections(section)
) classes
ON CONFLICT DO NOTHING;

-- students.created_by_user_id is mandatory. Use an existing account as the
-- administrative creator; skip demo students in an empty identity database.
DO $$
DECLARE
    creator_id UUID;
    student_index INTEGER;
    class_name TEXT;
    class_id UUID;
    demo_first_names TEXT[] := ARRAY[
        'DemoAna', 'DemoMihai', 'DemoElena', 'DemoRadu', 'DemoIrina',
        'DemoVictor', 'DemoMaria', 'DemoAndrei', 'DemoSofia', 'DemoPaul',
        'DemoDaria', 'DemoAlex', 'DemoIoana', 'DemoDavid', 'DemoNadia',
        'DemoMatei', 'DemoAlina', 'DemoVlad', 'DemoIrina2', 'DemoTudor',
        'DemoLuca', 'DemoBianca', 'DemoSergiu', 'DemoEva', 'DemoDorin',
        'DemoCarmen', 'DemoPetru', 'DemoLidia', 'DemoBogdan', 'DemoIlinca'
    ];
    demo_last_names TEXT[] := ARRAY[
        'Testescu', 'Exemplu', 'Fictiv', 'Modelaru', 'Demonstrativ',
        'Testaru', 'Simulare', 'Mockov', 'Probescu', 'Fictiv',
        'Testescu', 'Exemplu', 'Fictiv', 'Modelaru', 'Demonstrativ',
        'Testaru', 'Simulare', 'Mockov', 'Probescu', 'Fictiv',
        'Testescu', 'Exemplu', 'Fictiv', 'Modelaru', 'Demonstrativ',
        'Testaru', 'Simulare', 'Mockov', 'Probescu', 'Fictiv'
    ];
BEGIN
    SELECT id INTO creator_id FROM user_accounts ORDER BY created_at, id LIMIT 1;
    IF creator_id IS NOT NULL THEN
        FOR student_index IN 1..30 LOOP
            class_name := ((student_index - 1) / 2 + 1)::TEXT ||
                          CASE WHEN student_index % 2 = 1 THEN '-A' ELSE '-B' END;
            SELECT id INTO class_id
            FROM school_classes
            WHERE LOWER(name) = LOWER(class_name)
              AND LOWER(academic_year) = '2026-2027';

            INSERT INTO students (
                id, registration_code, first_name, last_name, date_of_birth,
                status, school_class_id, created_by_user_id, created_at, updated_at, version
            ) VALUES (
                md5('eduincluziv-demo-student-' || student_index)::uuid,
                'DEMO-2627-' || LPAD(student_index::TEXT, 3, '0'),
                demo_first_names[student_index],
                demo_last_names[student_index],
                DATE '2010-01-01' + (student_index * 37),
                CASE WHEN student_index % 3 = 0 THEN 'AT_RISK' ELSE 'NORMAL' END,
                class_id,
                creator_id,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP,
                0
            ) ON CONFLICT DO NOTHING;
        END LOOP;
    END IF;
END $$;
