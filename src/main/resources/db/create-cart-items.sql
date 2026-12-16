-- ============================================================
-- Подготовка PostgreSQL для Wildberries Cart Tracker
-- База: Tracker (имя БД можно поменять в application.properties)
--
-- Обычно запускать этот скрипт не нужно: таблицу создаёт Flyway
-- миграцией V1__create_cart_items.sql при старте приложения.
-- Скрипт оставлен как ручной fallback.
-- ============================================================

-- ШАГ 1 (только если базы ещё нет). Выполнить ОТДЕЛЬНО, подключившись к БД postgres:
-- CREATE DATABASE "Tracker";
--
-- ШАГ 2. Подключитесь к базе Tracker и выполните создание таблицы:

CREATE TABLE IF NOT EXISTS cart_items (
    article    VARCHAR(255)   PRIMARY KEY,
    name       VARCHAR(255)   NOT NULL,
    price      NUMERIC(19, 2) NOT NULL,
    min_price  NUMERIC(19, 2) NOT NULL
);

-- Приведение старой таблицы (если она была создана предыдущей версией):
ALTER TABLE cart_items DROP COLUMN IF EXISTS id;
ALTER TABLE cart_items DROP COLUMN IF EXISTS scanned_at;
ALTER TABLE cart_items ADD COLUMN IF NOT EXISTS min_price NUMERIC(19, 2);
UPDATE cart_items SET min_price = price WHERE min_price IS NULL;
ALTER TABLE cart_items ALTER COLUMN min_price SET NOT NULL;

-- Если article ещё не первичный ключ, а у таблицы есть старый PK —
-- раскомментируйте и выполните строку ниже (замените имя ограничения при необходимости):
-- ALTER TABLE cart_items DROP CONSTRAINT IF EXISTS cart_items_pkey;
-- ALTER TABLE cart_items ADD PRIMARY KEY (article);
