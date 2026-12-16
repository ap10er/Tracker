# Wildberries Cart Tracker

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-336791?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Flyway](https://img.shields.io/badge/Flyway-CC0200?logo=flyway&logoColor=white)](https://flywaydb.org/)
[![Playwright](https://img.shields.io/badge/Playwright-1.55-45ba4b?logo=playwright&logoColor=white)](https://playwright.dev/)
[![Telegram](https://img.shields.io/badge/Telegram-Bot%20API-26A5E4?logo=telegram&logoColor=white)](https://core.telegram.org/bots/api)

Консольное Java + Spring Boot приложение, которое сканирует корзину Wildberries Беларуси (`https://www.wildberries.by/lk/basket`) через Playwright, сохраняет товары в PostgreSQL, отслеживает **исторический минимум цены** по каждому артикулу и отправляет отчёт в **Telegram**.

## Что делает

- Открывает корзину Wildberries в headless Firefox через Playwright.
- Использует постоянный профиль браузера (`./wildberries-profile`) — cookies, localStorage, sessionStorage и IndexedDB сохраняются между запусками, повторная авторизация не требуется.
- Проверяет авторизацию (`_sys_auth` в localStorage): при анонимной сессии сканирование прерывается с понятной ошибкой, БД не изменяется.
- Собирает с товаров в корзине название, артикул и текущую цену.
- Синхронизирует таблицу `cart_items` в PostgreSQL **одной транзакцией**:
  - новые товары добавляются,
  - у существующих обновляется цена и пересчитывается `min_price`,
  - товары, которых больше нет в корзине, удаляются.
- Отличает реально пустую корзину от сбоя парсинга: при пустой корзине таблица очищается и отправляется `📭 Корзина пуста`; при нераспознанной разметке скан считается неудачным и БД не трогается.
- Отправляет в Telegram HTML-отчёт: текущая цена, минимальная цена, отметка `🔥 МИНИМУМ`, разница с минимумом; длинные списки разбиваются на несколько сообщений.
- Завершается автоматически с кодом `0` при успехе и `1` при ошибке (при ошибке пытается отправить уведомление в Telegram).

## Требования

- Java 25+
- Maven (используйте `./mvnw` или `mvnw.cmd`)
- PostgreSQL
- Firefox для Playwright
- Telegram-бот (токен от [@BotFather](https://t.me/BotFather)) и chatId получателя

## Установка браузера Playwright

После первой сборки выполните:

```bash
./mvnw exec:java -e -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install firefox"
```

Для Windows:

```powershell
.\mvnw.cmd exec:java -e "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install firefox"
```

## Секреты: файл `psw.env`

Пароль БД, токен Telegram-бота и chatId получателя хранятся в файле `psw.env` в корне проекта. Файл добавлен в `.gitignore` и не попадает в JAR. Шаблон — [`psw.env.example`](psw.env.example):

```properties
DB_USER=postgres
DB_PASSWORD=<ваш_пароль>
TELEGRAM_BOT_TOKEN=<токен_бота>
TELEGRAM_CHAT_ID=<числовой chatId получателя>
```

Файл подключается стандартным механизмом Spring Boot:

```properties
spring.config.import=optional:file:./psw.env[.properties]
```

При запуске из другой рабочей директории или из JAR положите `psw.env` в рабочую директорию либо задайте те же переменные окружения.

> Не коммитьте `psw.env`. Если реальные секреты уже попадали в git-историю, токен нужно перевыпустить, пароль сменить, а историю очистить.

## Первичная авторизация Wildberries

1. В [`application.properties`](src/main/resources/application.properties) установите `wildberries.headless=false`.
2. Запустите приложение — откроется видимый Firefox с корзиной.
3. Войдите в аккаунт Wildberries. Нажмите Enter в терминале (или подождите до 120 секунд).
4. Профиль браузера сохранится в `./wildberries-profile` (папка в `.gitignore`). В логе проверьте строку `Состояние авторизации (_sys_auth)` — там не должно быть `unauth`.
5. Верните `wildberries.headless=true` и запустите приложение — выполнится сканирование и отправка отчёта.

Старый файл `wildberries-storage-state.json` больше не используется — его можно удалить.

## Настройка

Файл [`src/main/resources/application.properties`](src/main/resources/application.properties):

```properties
spring.application.name=Tracker
spring.config.import=optional:file:./psw.env[.properties]

spring.datasource.url=jdbc:postgresql://localhost:5432/Tracker
spring.datasource.username=${DB_USER}
spring.datasource.password=${DB_PASSWORD}
spring.datasource.driver-class-name=org.postgresql.Driver

spring.jpa.hibernate.ddl-auto=none
spring.jpa.open-in-view=false
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect

spring.flyway.enabled=true
spring.flyway.locations=classpath:db/migration
spring.flyway.baseline-on-migrate=true

wildberries.cart-url=https://www.wildberries.by/lk/basket
wildberries.user-data-dir=./wildberries-profile
wildberries.headless=true

telegram.bot-token=${TELEGRAM_BOT_TOKEN}
telegram.bot-username=Ozon_trackbot
telegram.chat-id=${TELEGRAM_CHAT_ID:}
```

| Параметр | Описание |
|---|---|
| `spring.datasource.url` | JDBC-URL PostgreSQL |
| `DB_USER` / `DB_PASSWORD` | Учётные данные БД из `psw.env` |
| `wildberries.cart-url` | URL корзины Wildberries |
| `wildberries.user-data-dir` | Папка постоянного профиля Firefox |
| `wildberries.headless` | `true` — сканирование; `false` — режим захвата сессии |
| `TELEGRAM_BOT_TOKEN` | Токен бота из `psw.env` |
| `telegram.bot-username` | Имя бота (для логов) |
| `TELEGRAM_CHAT_ID` | Числовой chatId получателя отчёта (обязателен) |

## Запуск

```bash
./mvnw spring-boot:run
```

Для Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Переменная `JAVA_HOME` должна указывать на JDK 25+.

Сборка и запуск JAR:

```bash
./mvnw clean package
java -jar target/Tracker-0.0.1-SNAPSHOT.jar
```

Приложение выполняет сканирование один раз и завершается. Для регулярного отслеживания запускайте его по расписанию (cron / Планировщик заданий Windows).

### Запуск из IntelliJ IDEA

1. `Run` → `Edit Configurations...`
2. `+` → **Spring Boot**
3. Main class: `com.ap10er.tracker.TrackerApplication`
4. `Apply` → `Run`

Рабочая директория должна быть корнем проекта, чтобы нашёлся `./psw.env`.

## База данных и миграции Flyway

Создайте пустую базу (если её ещё нет):

```sql
CREATE DATABASE "Tracker";
```

Схему создаёт Flyway при старте приложения:

- [`V1__create_cart_items.sql`](src/main/resources/db/migration/V1__create_cart_items.sql) — создаёт таблицу `cart_items` с актуальной структурой;
- [`V2__add_min_price_to_cart_items.sql`](src/main/resources/db/migration/V2__add_min_price_to_cart_items.sql) — приводит к актуальной структуре старую таблицу (`id`, `scanned_at`, `min_price`, PK по `article`).

Итоговая структура `cart_items`:

| Колонка | Тип | Описание |
|---|---|---|
| `article` | `VARCHAR(255)` PK | Артикул Wildberries |
| `name` | `VARCHAR(255)` NOT NULL | Название товара |
| `price` | `NUMERIC(19,2)` NOT NULL | Текущая цена |
| `min_price` | `NUMERIC(19,2)` NOT NULL | Минимальная цена за всё время наблюдений |

Файл [`create-cart-items.sql`](src/main/resources/db/create-cart-items.sql) оставлен как ручной fallback и обычно не нужен.

## Отчёт в Telegram

- Отправка идёт напрямую через Telegram Bot API (`telegrambots-client`), без long polling.
- Получатель берётся из `TELEGRAM_CHAT_ID`; если он не задан, отчёт не отправляется, приложение завершается с кодом `1`.
- Товары сортируются так, что достигшие минимума идут первыми; длинные списки разбиваются на сообщения до 4096 символов.
- HTML-спецсимволы в названиях экранируются.
- Если корзина пуста, отправляется `📭 Корзина пуста`.
- При ошибке сканирования отправляется короткое уведомление об ошибке (если chatId задан).

## Диагностика: товары не находятся

При каждом сканировании сохраняется HTML страницы в `wildberries-cart-dump.html` (в `.gitignore`), а в лог пишутся URL, заголовок, состояние `_sys_auth` и количество найденных элементов по каждому селектору.

Если в логе `Найдено товаров в корзине Wildberries: 0`:

1. Проверьте URL — должна быть корзина, а не логин/капча.
2. Проверьте `_sys_auth` — при `unauth` повторите авторизацию (`wildberries.headless=false`).
3. Откройте `wildberries-cart-dump.html`, найдите реальный класс карточки и добавьте селектор в `CARD_SELECTORS` в [`WildberriesCartScanner`](src/main/java/com/ap10er/tracker/service/WildberriesCartScanner.java).

Сейчас используются селекторы:

- карточка: `[data-basket-item-id]`, `[class*='listItemWrap']`, `[class*='listItemGood']`, `.basket__item`, `[class*='basket-item']`, `[data-bag-item]`, `[class*='basketItem']`, `[class*='cartItem']`, `[class*='productCard']`, `[class*='goodsItem']`, `[class*='itemWrap']`, `a[href*='/catalog/']`;
- название: `[class*='goodInfoName']`, `[class*='goodInfoTitle']`, ссылка `a[href*='/catalog/']`;
- цена: `[class*='listItemPriceWithoutWallet']`, `[class*='listItemPrice']` (кроме `priceOld`), `[class*='finalPrice']`, `[class*='wrapPrice']`.

Парсер цен понимает форматы `302,50 BYN`, `1 234,56 BYN`, `1 234 BYN`, `590`. Если цену определить не удалось, позиция пропускается (цена `0.01` больше не подставляется).

## Тесты

```bash
./mvnw test
```

Тесты используют H2 в памяти, отключают раннеры и Telegram-бота, не открывают браузер и не меняют файлы сессии. Есть юнит-тесты на парсер цен и HTML-экранирование.

## Структура проекта

```text
src/main/java/com/ap10er/tracker/
├── TrackerApplication.java
├── config/
│   ├── TelegramProperties.java
│   └── WildberriesProperties.java
├── model/CartItem.java
├── repository/CartItemRepository.java
├── runner/
│   ├── CartScanRunner.java
│   └── SessionCaptureRunner.java
└── service/
    ├── CartStorageService.java
    ├── CartTelegramBot.java
    ├── PriceParser.java
    ├── WildberriesCartScanner.java
    └── WildberriesSessionSupport.java

src/main/resources/
├── application.properties
└── db/
    ├── create-cart-items.sql
    └── migration/
        ├── V1__create_cart_items.sql
        └── V2__add_min_price_to_cart_items.sql

src/test/java/com/ap10er/tracker/
├── TrackerApplicationTests.java
└── service/
    ├── CartTelegramBotTest.java
    └── PriceParserTest.java

psw.env.example
```

## Известные ограничения

- Скрейпинг разметки Wildberries остаётся хрупким: при изменении вёрстки нужно обновлять селекторы.
- В БД хранятся только текущая и минимальная цена без истории по датам; при удалении товара из корзины его минимум теряется.
- Приложение одноразовое; расписание запусков настраивается внешне.
