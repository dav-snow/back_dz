# Домашнее задание 2. «И пришла Весна»

Тот же HTTP-сервис, что в задании 1, но переписанный на Spring Boot со слоистой
архитектурой и внедрением зависимостей.

Предметная область — персонажи и предметы: воин и маг могут экипировать оружие
и броню, получать урон и пить зелья.

## Стек

| Что | Что используем |
|---|---|
| Язык | Java 21 |
| Фреймворк | Spring Boot 4.2.0 (`spring-boot-starter-webmvc`) |
| Валидация | `spring-boot-starter-validation` (Jakarta Validation) |
| Тесты | `spring-boot-starter-test` (JUnit 5) |
| Данные | в памяти, без БД |

Сторонних библиотек, кроме перечисленных стартеров и их транзитивных
зависимостей, нет.

## Слои

```
app
├── Application.java        @SpringBootApplication
├── domain/                 данные и правила, без Spring и без HTTP
│   ├── Character           персонаж: hp, экипировка
│   ├── GameItem            предмет: тип, редкость, сила, кто надел
│   ├── CharacterKind       WARRIOR / MAGE — свои max HP и допустимые предметы
│   ├── ItemKind            SWORD, STAFF, PLATE, ROBE, POTION
│   ├── Slot                weapon / armor
│   ├── ItemRarity          COMMON / RARE / EPIC
│   └── GameException       ошибка правил: BAD_REQUEST / NOT_FOUND / CONFLICT
├── repository/             @Repository, только хранение в памяти
│   ├── CharacterRepository
│   └── ItemRepository
├── service/
│   └── GameService         @Service, вся предметная логика
└── web/                    @RestController, DTO и обработка ошибок
    ├── PingController      GET /ping
    ├── CharacterController CRUD + equip/unequip/use/damage
    ├── ItemController      CRUD + фильтры
    ├── ApiExceptionHandler @RestControllerAdvice, единый формат ошибок
    ├── PayloadSizeFilter   лимит тела запроса (413)
    └── dto/                record'ы запросов с аннотациями валидации
```

Зависимости передаются через конструкторы (`@Service` получает репозитории,
контроллеры — сервис). Домен ничего не знает ни о Spring, ни об HTTP, поэтому
тесты предметной логики обходятся без запуска контекста.

## Запуск

```bash
.tools/mvn.cmd -f dz_2/pom.xml spring-boot:run
```

Сервер поднимается на `http://localhost:8080`. Проверка:

```bash
curl -i http://localhost:8080/ping
```

## Тесты

```bash
.tools/mvn.cmd -f dz_2/pom.xml test
```

58 юнит-тестов на `GameService` (персонажи, предметы, экипировка, урон, зелья).
Spring-контекст не поднимается: в `@BeforeEach` создаётся
`new GameService(new CharacterRepository(), new ItemRepository())`.

## API

| Метод | Путь | Описание |
|---|---|---|
| GET | `/ping` | проверка живости |
| GET | `/characters` | список, фильтр `?kind=WARRIOR\|MAGE` |
| POST | `/characters` | создание, 201 + `Location` |
| GET | `/characters/{id}` | получение |
| PUT | `/characters/{id}` | изменение имени и класса |
| DELETE | `/characters/{id}` | удаление (предметы освобождаются) |
| POST | `/characters/{id}/equip` | экипировать `{"itemId": "..."}` |
| POST | `/characters/{id}/unequip` | снять `{"slot": "weapon"\|"armor"}` |
| POST | `/characters/{id}/use` | выпить зелье `{"itemId": "..."}` |
| POST | `/characters/{id}/damage` | получить урон `{"amount": 1..1000}` |
| GET | `/items` | список, фильтры `?kind=`, `?rarity=`, `?free=true\|false` |
| POST | `/items` | создание, 201 + `Location` |
| GET | `/items/{id}` | получение |
| PUT | `/items/{id}` | изменение (тип менять нельзя) |
| DELETE | `/items/{id}` | удаление свободного предмета |

Ошибки приходят в едином формате:

```json
{"error": "conflict", "message": "Слот weapon уже занят"}
```

| Код | Когда |
|---|---|
| 400 | невалидные данные, битый JSON, неверный query-параметр |
| 404 | нет ресурса или пути |
| 405 | неподдерживаемый метод (с заголовком `Allow`) |
| 409 | нарушены правила предметной области |
| 413 | тело запроса больше 1 МБ |
| 415 | нет `Content-Type: application/json` |

## Проверка запросами curl

```bash
bash dz_2/requests.sh
```

Файл проходит по всем операциям, включая ошибочные сценарии.
