#!/usr/bin/env bash

# Проверка всех операций сервиса (успешные и ошибочные сценарии).
# Сначала собрать и запустить сервер:
#   cd dz_3 && ./mvnw spring-boot:run
# Затем в другом окне:
#   bash dz_3/requests.sh

BASE=${BASE:-http://localhost:8080}
JSON="Content-Type: application/json"

section() {
    echo
    echo "===== $1 ====="
}

new_id() {
    grep -o '"id":"[0-9a-f-]*"' | head -n 1 | cut -d'"' -f4
}

section "ping"
curl -i -s "$BASE/ping"

section "создание персонажей"
WARRIOR=$(curl -s -X POST "$BASE/characters" -H "$JSON" -d '{"name":"Артур","kind":"WARRIOR"}' | new_id)
MAGE=$(curl -s -X POST "$BASE/characters" -H "$JSON" -d '{"name":"Мерлин","kind":"MAGE"}' | new_id)
echo "WARRIOR=$WARRIOR"
echo "MAGE=$MAGE"

section "список персонажей"
curl -i -s "$BASE/characters"

section "фильтр персонажей по классу"
curl -i -s "$BASE/characters?kind=MAGE"

section "список персонажей с надетым (подробный)"
curl -i -s "$BASE/characters?withItems=true"

section "получение персонажа"
curl -i -s "$BASE/characters/$WARRIOR"

section "изменение персонажа"
curl -i -s -X PUT "$BASE/characters/$MAGE" -H "$JSON" -d '{"name":"Мерлин Великий","kind":"MAGE","level":5}'

section "создание предметов"
SWORD=$(curl -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Стальной меч","kind":"SWORD","rarity":"COMMON","power":10}' | new_id)
SWORD2=$(curl -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Второй меч","kind":"SWORD","rarity":"RARE","power":15}' | new_id)
STAFF=$(curl -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Посох","kind":"STAFF","rarity":"EPIC","power":12}' | new_id)
PLATE=$(curl -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Латы","kind":"PLATE","rarity":"RARE","power":8}' | new_id)
POTION1=$(curl -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Зелье лечения","kind":"POTION","rarity":"COMMON","power":40}' | new_id)
POTION2=$(curl -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Большое зелье","kind":"POTION","rarity":"RARE","power":50}' | new_id)
POTION3=$(curl -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Лишнее зелье","kind":"POTION","rarity":"COMMON","power":20}' | new_id)

section "список предметов"
curl -i -s "$BASE/items"

section "фильтр предметов по типу"
curl -i -s "$BASE/items?kind=POTION"

section "фильтр предметов по редкости"
curl -i -s "$BASE/items?rarity=RARE"

section "фильтр свободных предметов"
curl -i -s "$BASE/items?free=true"

section "список предметов с владельцем (подробный)"
curl -i -s "$BASE/items?withOwner=true"

section "получение предмета"
curl -i -s "$BASE/items/$SWORD"

section "изменение предмета"
curl -i -s -X PUT "$BASE/items/$SWORD2" -H "$JSON" -d '{"name":"Клинок","rarity":"EPIC","power":14}'

section "экипировка меча воину"
curl -i -s -X POST "$BASE/characters/$WARRIOR/equip" -H "$JSON" -d "{\"itemId\":\"$SWORD\"}"

section "фильтр занятых предметов"
curl -i -s "$BASE/items?free=false"

section "ошибка: класс не может использовать предмет"
curl -i -s -X POST "$BASE/characters/$WARRIOR/equip" -H "$JSON" -d "{\"itemId\":\"$STAFF\"}"

section "ошибка: зелье нельзя экипировать"
curl -i -s -X POST "$BASE/characters/$WARRIOR/equip" -H "$JSON" -d "{\"itemId\":\"$POTION1\"}"

section "ошибка: предмет уже экипирован"
curl -i -s -X POST "$BASE/characters/$MAGE/equip" -H "$JSON" -d "{\"itemId\":\"$SWORD\"}"

section "экипировка лат воину"
curl -i -s -X POST "$BASE/characters/$WARRIOR/equip" -H "$JSON" -d "{\"itemId\":\"$PLATE\"}"

section "ошибка: слот уже занят"
curl -i -s -X POST "$BASE/characters/$WARRIOR/equip" -H "$JSON" -d "{\"itemId\":\"$SWORD2\"}"

section "снятие лат"
curl -i -s -X POST "$BASE/characters/$WARRIOR/unequip" -H "$JSON" -d '{"slot":"armor"}'

section "ошибка: слот уже пуст"
curl -i -s -X POST "$BASE/characters/$WARRIOR/unequip" -H "$JSON" -d '{"slot":"armor"}'

section "ошибка: неизвестный слот"
curl -i -s -X POST "$BASE/characters/$WARRIOR/unequip" -H "$JSON" -d '{"slot":"head"}'

section "урон персонажу"
curl -i -s -X POST "$BASE/characters/$WARRIOR/damage" -H "$JSON" -d '{"amount":50}'

section "использование зелья"
curl -i -s -X POST "$BASE/characters/$WARRIOR/use" -H "$JSON" -d "{\"itemId\":\"$POTION1\"}"

section "ошибка: зелье уже использовано"
curl -i -s -X POST "$BASE/characters/$WARRIOR/use" -H "$JSON" -d "{\"itemId\":\"$POTION1\"}"

section "урон персонажу"
curl -i -s -X POST "$BASE/characters/$WARRIOR/damage" -H "$JSON" -d '{"amount":20}'

section "зелье восстанавливает здоровье"
curl -i -s -X POST "$BASE/characters/$WARRIOR/use" -H "$JSON" -d "{\"itemId\":\"$POTION2\"}"

section "ошибка: здоровье уже полное"
curl -i -s -X POST "$BASE/characters/$WARRIOR/use" -H "$JSON" -d "{\"itemId\":\"$POTION3\"}"

section "ошибка: использовать не зелье"
curl -i -s -X POST "$BASE/characters/$WARRIOR/use" -H "$JSON" -d "{\"itemId\":\"$SWORD2\"}"

section "экипировка посоха магу"
curl -i -s -X POST "$BASE/characters/$MAGE/equip" -H "$JSON" -d "{\"itemId\":\"$STAFF\"}"

section "ошибка: смена класса с неподходящим предметом"
curl -i -s -X PUT "$BASE/characters/$MAGE" -H "$JSON" -d '{"name":"Мерлин","kind":"WARRIOR"}'

section "снятие посоха"
curl -i -s -X POST "$BASE/characters/$MAGE/unequip" -H "$JSON" -d '{"slot":"weapon"}'

section "создание второго воина для передачи предмета"
RECEIVER=$(curl -s -X POST "$BASE/characters" -H "$JSON" -d '{"name":"Ланселот","kind":"WARRIOR"}' | new_id)
echo "RECEIVER=$RECEIVER"

section "передача надетого меча второму воину (операция над двумя объектами)"
curl -i -s -X POST "$BASE/characters/$WARRIOR/transfer-item" -H "$JSON" \
    -d "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$RECEIVER\"}"

section "персонажи после передачи: у кого какой предмет"
curl -i -s "$BASE/characters?withItems=true"

section "ошибка: повторная передача уже снятого предмета"
curl -i -s -X POST "$BASE/characters/$WARRIOR/transfer-item" -H "$JSON" \
    -d "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$RECEIVER\"}"

section "ошибка: передача предмета самому себе"
curl -i -s -X POST "$BASE/characters/$RECEIVER/transfer-item" -H "$JSON" \
    -d "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$RECEIVER\"}"

section "ошибка: получатель не может использовать предмет"
curl -i -s -X POST "$BASE/characters/$RECEIVER/transfer-item" -H "$JSON" \
    -d "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$MAGE\"}"

section "ошибка: передача свободного предмета"
curl -i -s -X POST "$BASE/characters/$WARRIOR/transfer-item" -H "$JSON" \
    -d "{\"itemId\":\"$POTION3\",\"toCharacterId\":\"$RECEIVER\"}"

section "ошибка: получатель не найден"
curl -i -s -X POST "$BASE/characters/$WARRIOR/transfer-item" -H "$JSON" \
    -d "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"unknown-id\"}"

section "ошибка: у получателя занят слот"
RECEIVER2=$(curl -s -X POST "$BASE/characters" -H "$JSON" -d '{"name":"Галахад","kind":"WARRIOR"}' | new_id)
SWORD3=$(curl -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Третий меч","kind":"SWORD","rarity":"COMMON","power":9}' | new_id)
curl -s -X POST "$BASE/characters/$RECEIVER2/equip" -H "$JSON" -d "{\"itemId\":\"$SWORD3\"}" > /dev/null
curl -i -s -X POST "$BASE/characters/$RECEIVER/transfer-item" -H "$JSON" \
    -d "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$RECEIVER2\"}"

section "передача меча обратно воину"
curl -i -s -X POST "$BASE/characters/$RECEIVER/transfer-item" -H "$JSON" \
    -d "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$WARRIOR\"}"

section "смена класса после снятия"
curl -i -s -X PUT "$BASE/characters/$MAGE" -H "$JSON" -d '{"name":"Мерлин","kind":"WARRIOR"}'

section "ошибка: удаление экипированного предмета"
curl -i -s -X DELETE "$BASE/items/$SWORD"

section "удаление персонажа (предметы освобождаются)"
curl -i -s -X DELETE "$BASE/characters/$WARRIOR"

section "удаление предмета после освобождения"
curl -i -s -X DELETE "$BASE/items/$SWORD"

section "удаление свободного предмета"
curl -i -s -X DELETE "$BASE/items/$SWORD2"

section "ошибка: зелье поверженному персонажу"
curl -i -s -X POST "$BASE/characters/$MAGE/damage" -H "$JSON" -d '{"amount":1000}'
curl -i -s -X POST "$BASE/characters/$MAGE/use" -H "$JSON" -d "{\"itemId\":\"$POTION3\"}"

section "ошибка: персонаж не найден"
curl -i -s "$BASE/characters/unknown-id"

section "ошибка: предмет не найден"
curl -i -s "$BASE/items/unknown-id"

section "ошибка: метод не поддерживается"
curl -i -s -X PATCH "$BASE/characters/$MAGE"

section "ошибка: неизвестный путь"
curl -i -s "$BASE/unknown"

section "ошибка: неизвестное действие"
curl -i -s -X POST "$BASE/characters/$MAGE/fly" -H "$JSON" -d '{}'

section "ошибка: битый JSON"
curl -i -s -X POST "$BASE/characters" -H "$JSON" -d '{"name":'

section "ошибка: пустое тело"
curl -i -s -X POST "$BASE/characters" -H "$JSON" -d ''

section "ошибка: без Content-Type"
curl -i -s -X POST "$BASE/characters" -d '{"name":"Без заголовка","kind":"MAGE"}'

section "ошибка: неизвестный класс"
curl -i -s -X POST "$BASE/characters" -H "$JSON" -d '{"name":"Робот","kind":"ROBOT"}'

section "ошибка: пустое имя"
curl -i -s -X POST "$BASE/characters" -H "$JSON" -d '{"name":"   ","kind":"MAGE"}'

section "ошибка: отрицательный power"
curl -i -s -X POST "$BASE/items" -H "$JSON" -d '{"name":"Антимеч","kind":"SWORD","power":-5}'

section "ошибка: неверный фильтр free"
curl -i -s "$BASE/items?free=maybe"

section "ошибка: урон вне диапазона"
curl -i -s -X POST "$BASE/characters/$MAGE/damage" -H "$JSON" -d '{"amount":0}'

section "ошибка: уровень вне диапазона"
curl -i -s -X PUT "$BASE/characters/$MAGE" -H "$JSON" -d '{"name":"Мерлин","kind":"MAGE","level":101}'
