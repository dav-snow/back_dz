-- Снимаем только ошибочно экипированные вещи. Их владельцы и сами вещи сохраняются.
update game_items i
set owner_character_id = null, version = i.version + 1
from characters c
where c.id = i.owner_character_id and i.owner_user_id <> c.owner_user_id;

alter table characters
    add constraint characters_id_owner_unique unique (id, owner_user_id);

alter table game_items
    drop constraint game_items_owner_fk,
    add constraint game_items_wearer_owner_fk
        foreign key (owner_character_id, owner_user_id)
        references characters (id, owner_user_id)
        on delete set null (owner_character_id);
