-- Версия 4: пользователи, роли и принадлежность ресурсов.
--
-- 1. Появляется таблица учётных записей app_users (user — зарезервированное
--    слово PostgreSQL). Логин уникален без учёта регистра: уникальный индекс
--    по lower(username).
-- 2. Создаётся встроенный администратор: логин admin, пароль admin123
--    (в базе лежит только BCrypt-хэш). Его можно сменить/заблокировать через
--    API администратора; это стартовая учётная запись для управления сервисом.
-- 3. Существующие персонажи и предметы получают владельца — этого
--    администратора. Так накопленные данные сохраняются и сразу доступны в
--    новой модели доступа (пункт 6 ТЗ).
-- 4. Колонки owner_user_id обязательны, это внешние ключи с ON DELETE CASCADE:
--    при удалении учётной записи её ресурсы удаляются вместе с ней.

create table app_users (
    id            uuid         primary key,
    username      varchar(64)  not null,
    password_hash varchar(100) not null,
    role          varchar(16)  not null,
    enabled       boolean      not null default true,
    version       bigint       not null default 0,
    constraint app_users_role_valid check (role in ('USER', 'ADMIN')),
    constraint app_users_username_length check (char_length(username) between 3 and 64),
    constraint app_users_password_hash_not_blank check (char_length(password_hash) > 0)
);

create unique index app_users_username_unique on app_users (lower(username));

insert into app_users (id, username, password_hash, role, enabled, version)
values (
    '00000000-0000-0000-0000-000000000001',
    'admin',
    '$2a$10$15t0ZzNDVsfhr2RniMbEnuJvNO6nwEZML4QKiNyLY9wQbWOrcK7m6',
    'ADMIN',
    true,
    0
);

alter table characters
    add column owner_user_id uuid;

alter table game_items
    add column owner_user_id uuid;

-- Все ранее накопленные строки переходят администратору.
update characters set owner_user_id = '00000000-0000-0000-0000-000000000001' where owner_user_id is null;
update game_items set owner_user_id = '00000000-0000-0000-0000-000000000001' where owner_user_id is null;

alter table characters
    alter column owner_user_id set not null,
    add constraint characters_owner_user_fk foreign key (owner_user_id)
        references app_users (id) on delete cascade;

alter table game_items
    alter column owner_user_id set not null,
    add constraint game_items_owner_user_fk foreign key (owner_user_id)
        references app_users (id) on delete cascade;

create index characters_owner_user_idx on characters (owner_user_id);
create index game_items_owner_user_idx on game_items (owner_user_id);
