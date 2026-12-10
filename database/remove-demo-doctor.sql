-- Для БД dental_clinic. Остановите приложение и сделайте резервную копию.
-- Удаляются только неизменённый демонстрационный профиль и его учебный аккаунт.
-- При наличии связанных данных или изменённых реквизитов весь запрос отменяется.
BEGIN;
DO $$
DECLARE
    demo_id bigint;
    demo_login varchar;
BEGIN
    IF current_database() <> 'dental_clinic' THEN
        RAISE EXCEPTION 'Выберите рабочую БД dental_clinic (не postgres и не тестовую).';
    END IF;
    IF (SELECT count(*) FROM doctors WHERE full_name='Демонстрационный врач' AND (username='doctor' OR username IS NULL)) > 1 THEN
        RAISE EXCEPTION 'Несколько совпадающих профилей. Требуется ручная проверка.';
    END IF;
    SELECT id, username INTO demo_id, demo_login FROM doctors
        WHERE full_name='Демонстрационный врач' AND (username='doctor' OR username IS NULL) FOR UPDATE;
    IF demo_id IS NULL THEN
        RAISE NOTICE 'Демонстрационный профиль не найден; ничего не удалено.';
        RETURN;
    END IF;
    IF EXISTS (SELECT 1 FROM doctors WHERE id=demo_id AND
        (specialization IS DISTINCT FROM 'Стоматолог-терапевт' OR nullif(trim(phone),'') IS NOT NULL OR nullif(trim(email),'') IS NOT NULL OR nullif(trim(photo_url),'') IS NOT NULL))
       OR EXISTS (SELECT 1 FROM appointments WHERE doctor_id=demo_id)
       OR EXISTS (SELECT 1 FROM schedule_slots WHERE doctor_id=demo_id)
       OR EXISTS (SELECT 1 FROM clinical_records WHERE author='doctor')
       OR EXISTS (SELECT 1 FROM payments WHERE received_by='doctor') THEN
        RAISE EXCEPTION 'Профиль изменён или связан с историей/расписанием. Ничего не удалено.';
    END IF;
    IF demo_login IS NOT NULL THEN
        IF EXISTS (SELECT 1 FROM users WHERE username='doctor' AND display_name IS DISTINCT FROM 'Демонстрационный врач')
           OR EXISTS (SELECT 1 FROM authorities WHERE username='doctor' AND authority <> 'ROLE_DOCTOR')
           OR EXISTS (SELECT 1 FROM patients WHERE username='doctor') THEN
            RAISE EXCEPTION 'Учётная запись изменена или используется другим профилем. Ничего не удалено.';
        END IF;
        DELETE FROM notification_reads WHERE username='doctor';
        INSERT INTO retired_usernames(username) VALUES ('doctor') ON CONFLICT DO NOTHING;
        DELETE FROM users WHERE username='doctor';
    END IF;
    DELETE FROM doctors WHERE id=demo_id;
    RAISE NOTICE 'Неиспользуемый демонстрационный врач удалён.';
END;
$$;
COMMIT;
