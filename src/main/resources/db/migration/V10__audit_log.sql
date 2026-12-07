-- ====================================================================
-- Лабораторная работа № 10, задание 3: журнал действий.
-- Запись пишется в той же транзакции, что и само действие: откат
-- действия откатывает и запись. Объект хранится типом и id-строкой
-- (ISBN, номер выдачи, имя пользователя) без внешнего ключа — запись
-- переживает удаление объекта (BOOK_DELETED).
-- ====================================================================
CREATE TABLE audit_log (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at  TIMESTAMPTZ  NOT NULL,
    username    VARCHAR(50)  NOT NULL,
    action      VARCHAR(20)  NOT NULL CHECK (action IN ('BOOK_CREATED', 'BOOK_UPDATED', 'BOOK_DELETED',
                                                        'LOAN_ISSUED', 'LOAN_RETURNED', 'FINE_PAID', 'USER_CREATED')),
    entity_type VARCHAR(20)  NOT NULL,
    entity_id   VARCHAR(64)  NOT NULL,
    description VARCHAR(500) NOT NULL
);

-- фильтры страницы журнала: по времени (сортировка), пользователю, действию
CREATE INDEX idx_audit_created_at ON audit_log (created_at DESC);
CREATE INDEX idx_audit_username ON audit_log (username);
CREATE INDEX idx_audit_action ON audit_log (action);
