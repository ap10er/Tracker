-- ============================================================
-- Создание таблицы cart_items (актуальная схема)
-- ============================================================

CREATE TABLE IF NOT EXISTS cart_items (
    article    VARCHAR(255)   PRIMARY KEY,
    name       VARCHAR(255)   NOT NULL,
    price      NUMERIC(19, 2) NOT NULL,
    min_price  NUMERIC(19, 2) NOT NULL
);
