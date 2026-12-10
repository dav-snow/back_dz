-- Версия 2: содержательное изменение схемы. Появляется связь «предмет надет на
-- персонажа»: внешний ключ с ON DELETE SET NULL (вещи освобождаются при удалении
-- персонажа) и частичный уникальный индекс, который не даёт занять один слот
-- дважды. Старые строки получают NULL — данные не теряются.

alter table game_items
    add column owner_character_id uuid,
    add column equipped_slot varchar(16),
    add constraint game_items_owner_fk foreign key (owner_character_id)
        references characters (id) on delete set null,
    add constraint game_items_slot_valid
        check (equipped_slot is null or equipped_slot in ('WEAPON', 'ARMOR')),
    add constraint game_items_owner_slot_together
        check ((owner_character_id is null) = (equipped_slot is null));

create unique index game_items_owner_slot_unique
    on game_items (owner_character_id, equipped_slot)
    where owner_character_id is not null;

create index game_items_owner_idx on game_items (owner_character_id);
