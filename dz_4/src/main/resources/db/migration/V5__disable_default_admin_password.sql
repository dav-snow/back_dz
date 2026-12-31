-- V4 могла быть применена ранее. Отзываем её публичный пароль отдельной миграцией.
-- Данные и UUID владельца сохраняются. При первом запуске пароль задаёт оператор.
update app_users
set password_hash = '!', enabled = false, version = version + 1
where id = '00000000-0000-0000-0000-000000000001'
  and password_hash = '$2a$10$15t0ZzNDVsfhr2RniMbEnuJvNO6nwEZML4QKiNyLY9wQbWOrcK7m6';
