-- Выполнить после резервного копирования, в рабочей БД dental_clinic, при остановленном приложении.
-- Необязательно при spring.jpa.hibernate.ddl-auto=update: Hibernate добавляет те же поля.
BEGIN;
ALTER TABLE doctors ADD COLUMN IF NOT EXISTS visit_price NUMERIC(10,2);
ALTER TABLE appointments ADD COLUMN IF NOT EXISTS visit_price NUMERIC(10,2);
ALTER TABLE patients ADD COLUMN IF NOT EXISTS policy_number VARCHAR(50);
COMMIT;
-- Не копируем старые цены услуг: действующий тариф каждому врачу назначает администратор.
-- Суммы прежних визитов не реконструируются, медицинская история не удаляется.
