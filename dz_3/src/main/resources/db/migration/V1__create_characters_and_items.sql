-- Версия 1: первоначальная схема. Персонажи и предметы из ДЗ-2 переезжают в
-- PostgreSQL. Связи между ними пока нет — она появится во второй миграции.
create table characters (
    id      uuid        primary key,
    name    varchar(64) not null,
    kind    varchar(16) not null,
    hp      integer     not null,
    version bigint      not null default 0,
    constraint characters_kind_valid check (kind in ('WARRIOR', 'MAGE')),
    constraint characters_hp_non_negative check (hp >= 0)
);

create table game_items (
    id      uuid        primary key,
    name    varchar(64) not null,
    kind    varchar(16) not null,
    rarity  varchar(16) not null,
    power   integer     not null,
    version bigint      not null default 0,
    constraint game_items_kind_valid check (kind in ('SWORD', 'STAFF', 'PLATE', 'ROBE', 'POTION')),
    constraint game_items_rarity_valid check (rarity in ('COMMON', 'RARE', 'EPIC')),
    constraint game_items_power_range check (power between 1 and 1000)
);
