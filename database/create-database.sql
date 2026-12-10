-- Выполнять через psql от имени postgres, подключение к базе postgres.
-- Повторный запуск сохраняет существующие роли, пароли и данные.
\set ON_ERROR_STOP on
SELECT 'CREATE ROLE dental_user LOGIN PASSWORD ''DentalClinic123!'''
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'dental_user') \gexec
SELECT 'CREATE DATABASE dental_clinic OWNER dental_user'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'dental_clinic') \gexec
GRANT CONNECT ON DATABASE dental_clinic TO dental_user;

SELECT 'CREATE ROLE dental_test LOGIN PASSWORD ''DentalTest123!'''
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'dental_test') \gexec
SELECT 'CREATE DATABASE dental_clinic_test OWNER dental_test'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'dental_clinic_test') \gexec
GRANT CONNECT ON DATABASE dental_clinic_test TO dental_test;
