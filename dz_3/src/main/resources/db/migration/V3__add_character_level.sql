-- Версия 3: у персонажа появился уровень. Изменение аддитивное: существующие
-- строки получают значение по умолчанию, поэтому обновление установки ничего не
-- теряет.
alter table characters
    add column level integer not null default 1,
    add constraint characters_level_range check (level between 1 and 100);
