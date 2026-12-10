# ДЗ 3 — данные в PostgreSQL

Продолжение [ДЗ-2](../dz_2): тот же сервис персонажей и предметов, но теперь всё
лежит в PostgreSQL, схемой управляет Flyway, а связь «предмет надет на
персонажа» живёт в базе.

## Что нового по сравнению с ДЗ-2

- Данные переживают перезапуск приложения: `Character` и `GameItem` — сущности
  JPA, репозитории — Spring Data.
- Пары «персонаж → надетые предметы» больше нет в памяти: у `game_items` есть
  `owner_character_id` (внешний ключ, `ON DELETE SET NULL`) и `equipped_slot`.
  Один слот нельзя занять дважды — это держит частичный уникальный индекс.
- Вместо `synchronized` в сервисе — транзакции и `@Version` (оптимистичная
  блокировка): одновременное изменение одной записи разводит база.
- Схему создают и меняют миграции Flyway, Hibernate только проверяет
  соответствие (`ddl-auto=validate`).

## Запуск

Нужен PostgreSQL 18. Проще всего — через `docker-compose.yml` в этой папке:

```bash
docker compose up -d
```

Получается база `game` на порту 5433 (логин/пароль `game`/`game`). Можно
использовать и свой сервер — параметры переопределяются переменными `DB_URL`,
`DB_USER`, `DB_PASSWORD`.

```bash
.tools/mvn.cmd -f dz_3/pom.xml spring-boot:run
```

При первом запуске Flyway создаст схему и применит все миграции. Проверка:

```bash
curl -i http://localhost:8080/ping
```

## Миграции

```
src/main/resources/db/migration
├── V1__create_characters_and_items.sql   персонажи и предметы
├── V2__add_item_ownership.sql            связь предмета с персонажем + слот
└── V3__add_character_level.sql           уровень персонажа
```

V2 — содержательное изменение: добавляет внешний ключ, ограничения и
уникальный индекс, не теряя строк, накопленных на версии 1. V3 — аддитивное
изменение с `default`, поэтому существующие персонажи получают уровень 1.

## Схема

```
characters (id uuid pk, name, kind, hp, level, version)
game_items (id uuid pk, name, kind, rarity, power,
            owner_character_id -> characters.id on delete set null,
            equipped_slot, version)
```

## API

Все ручки ДЗ-2 сохранились, ответы расширены (`level`, `equippedSlot`,
`ownerName`):

| Метод | Путь | Что делает |
|---|---|---|
| GET | `/characters` | список с надетым (через `@EntityGraph`, без N+1) |
| POST | `/characters` | создать, 201 + Location |
| GET | `/characters/{id}` | получить |
| PUT | `/characters/{id}` | переименовать / сменить класс |
| DELETE | `/characters/{id}` | удалить, при этом вещи освобождаются |
| POST | `/characters/{id}/equip` | надеть `{"itemId": "..."}` |
| POST | `/characters/{id}/unequip` | снять `{"slot": "weapon"\|"armor"}` |
| POST | `/characters/{id}/use` | выпить зелье |
| POST | `/characters/{id}/damage` | получить урон |
| GET | `/items` | список, фильтры `kind`, `rarity`, `free` |
| POST | `/items` | создать |
| GET | `/items/{id}` | получить (с именем владельца) |
| PUT | `/items/{id}` | изменить (тип менять нельзя) |
| DELETE | `/items/{id}` | удалить свободный предмет |

Ошибки в прежнем формате `{"error": "...", "message": "..."}`; коды 400, 404,
405, 409, 413, 415. Конфликт версий (`@Version`) и нарушения ограничений БД тоже
отдаются как 409.

## Тесты

```bash
.tools/mvn.cmd -f dz_3/pom.xml test
```

Домен (HP, классы, слоты, фабрики исключений) тестируется обычным `new`, без
Spring-контекста. Тесты сервиса и базы (связи, откаты транзакций, N+1,
сохранность данных при миграциях) — в работе.
