-- ====================================================================
-- Лабораторная работа № 6 — миграция V5
-- Доп. фича ЛР 5 (таблица users с ИНН) переименована в persons:
-- имя users по методичке ЛР 6 нужно для учётных записей.
-- Переименовываем и ограничения/последовательность, иначе новая таблица
-- users в V6 получит конфликт имён users_pkey, users_id_seq.
-- ====================================================================
ALTER TABLE users RENAME TO persons;
ALTER TABLE persons RENAME CONSTRAINT users_pkey TO persons_pkey;
ALTER TABLE persons RENAME CONSTRAINT users_inn_key TO persons_inn_key;
ALTER TABLE persons RENAME CONSTRAINT users_inn_check TO persons_inn_check;
ALTER SEQUENCE users_id_seq RENAME TO persons_id_seq;
