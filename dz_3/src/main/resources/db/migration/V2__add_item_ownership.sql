-- Версия 2: содержательное изменение схемы. Появляется связь «предмет надет на
-- персонажа»: внешний ключ с ON DELETE SET NULL (вещи освобождаются при удалении
-- персонажа) и частичный уникальный индекс, который не даёт занять один слот
-- дважды. Старые строки получают NULL — данные не теряются.
--
-- Слот не хранится «руками», а вычисляется базой из владельца и типа предмета.
-- Так ON DELETE SET NULL не может оставить предмет свободным, но со слотом:
-- при обнулении владельца сгенерированное значение слота тоже становится NULL,
-- и проверка «владелец и слот вместе» не нарушается даже при удалении персонажа
-- напрямую через SQL.

alter table game_items
    add column owner_character_id uuid,
    add constraint game_items_owner_fk foreign key (owner_character_id)
        references characters (id) on delete set null,
    add column equipped_slot varchar(16) generated always as (
        case
            when owner_character_id is null then null
            when kind in ('SWORD', 'STAFF') then 'WEAPON'
            when kind in ('PLATE', 'ROBE') then 'ARMOR'
            else null
        end
    ) stored,
    add constraint game_items_slot_valid
        check (equipped_slot is null or equipped_slot in ('WEAPON', 'ARMOR')),
    add constraint game_items_owner_slot_together
        check ((owner_character_id is null) = (equipped_slot is null));

create unique index game_items_owner_slot_unique
    on game_items (owner_character_id, equipped_slot)
    where owner_character_id is not null;

create index game_items_owner_idx on game_items (owner_character_id);
