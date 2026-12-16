-- Выполняется один раз при первой инициализации контейнера (пока volume пуст).
-- База для интеграционных тестов, чтобы после `docker compose up` сразу работал
-- `./mvnw test` без ручного CREATE DATABASE.
create database game_test owner game;
