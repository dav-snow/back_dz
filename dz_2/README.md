# ДЗ 2 — тот же сервис, но на Spring Boot

Переделал первое задание на Spring Boot: та же предметная область (персонажи и
предметы), но теперь со слоями и внедрением зависимостей.

## Что где

```
src/main/java/app
├── Application.java     точка входа
├── domain/              сущности и правила, Spring сюда не завезён
├── repository/          хранение в памяти
├── service/             GameService — вся логика
└── web/                 контроллеры, DTO, обработка ошибок
```

Домен ничего не знает ни про HTTP, ни про Spring — поэтому тесты логики пишутся
просто на `new`, без всяких `@SpringBootTest`.

## Запуск

```bash
.tools/mvn.cmd -f dz_2/pom.xml spring-boot:run
```

Поднимается на 8080. Проверка живости:

```bash
curl -i http://localhost:8080/ping
```

## Тесты

```bash
.tools/mvn.cmd -f dz_2/pom.xml test
```

78 тестов: сервис (CRUD, экипировка, урон, зелья) и сам домен (HP, слоты,
матрица «кто что носит»). Контекст Spring в тестах не поднимается:

```java
service = new GameService(new CharacterRepository(), new ItemRepository());
```

## API

| Метод | Путь | Что делает |
|---|---|---|
| GET | `/characters` | список, фильтр `?kind=WARRIOR\|MAGE` |
| POST | `/characters` | создать, отдаёт 201 + Location |
| GET | `/characters/{id}` | получить |
| PUT | `/characters/{id}` | переименовать / сменить класс |
| DELETE | `/characters/{id}` | удалить (предметы освобождаются) |
| POST | `/characters/{id}/equip` | надеть `{"itemId": "..."}` |
| POST | `/characters/{id}/unequip` | снять `{"slot": "weapon"\|"armor"}` |
| POST | `/characters/{id}/use` | выпить зелье `{"itemId": "..."}` |
| POST | `/characters/{id}/damage` | получить урон `{"amount": 1..1000}` |
| GET | `/items` | список, фильтры `kind`, `rarity`, `free` |
| POST | `/items` | создать |
| GET | `/items/{id}` | получить |
| PUT | `/items/{id}` | изменить (тип менять нельзя) |
| DELETE | `/items/{id}` | удалить свободный предмет |

Ошибки везде в одном формате, как и в первом задании:

```json
{"error": "conflict", "message": "Слот weapon уже занят"}
```

Коды: 400 — невалидные данные или битый JSON, 404 — нет такого ресурса или пути,
405 — не тот метод (`Allow` в заголовке), 409 — нарушено правило, 413 — тело
больше мегабайта, 415 — нет `Content-Type: application/json`.

## Проверка curl'ом

```bash
bash dz_2/requests.sh
```

Скрипт проходит по всем ручкам, включая ошибочные сценарии.

## Пара решений по ходу

- Репозитории держат данные в `ConcurrentHashMap`: Tomcat обрабатывает запросы
  параллельно, обычный `HashMap` тут не годится.
- Методы `GameService`, которые меняют состояние, помечены `synchronized`, чтобы
  два запроса не надели один и тот же предмет.
- Валидация есть и в аннотациях на DTO (быстрый отказ до контроллера), и в
  сервисе. Дублирование нарочное: сервис должен проверять данные, даже если его
  вызовут не из HTTP.
- Лимит на размер тела сделал фильтром — в первом задании он был прямо в
  `Json.readAll`.
