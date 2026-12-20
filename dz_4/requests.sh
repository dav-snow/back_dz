#!/usr/bin/env bash

# Проверка API от лица пользователей с разными полномочиями (успешные и
# ошибочные сценарии). Сначала собрать и запустить сервер:
#   cd dz_4 && ./mvnw spring-boot:run
# Затем в другом окне:
#   ADMIN_PASSWORD=... bash dz_4/requests.sh
#
# Используйте пароль администратора, заданный при первом запуске.
# Логины обычных пользователей уникальны за счёт суффикса времени.

set -euo pipefail

BASE=${BASE:-http://localhost:8080}
JSON="Content-Type: application/json"
ADMIN_USER=${ADMIN_USER:-admin}
ADMIN_PASS=${ADMIN_PASS:-${ADMIN_PASSWORD:-}}
: "${ADMIN_PASS:?Задайте ADMIN_PASSWORD или ADMIN_PASS для проверки API}"
SUFFIX=${SUFFIX:-$(date +%s)_$RANDOM}

ALICE="alice_$SUFFIX"
BOB="bob_$SUFFIX"
CAROL="carol_$SUFFIX"
PASS="password123"
AUTH="$ALICE:$PASS"

section() {
    echo
    echo "===== $1 ====="
}

# req METHOD PATH [BODY] — запрос с Basic-аутентификацией текущего AUTH,
# заголовки ответа и тело выводятся в консоль. Если BODY передан (даже пустой),
# уходит Content-Type: application/json.
req() {
    local method=$1 path=$2
    if [ $# -ge 3 ]; then
        curl -i -sS -u "$AUTH" -X "$method" "$BASE$path" -H "$JSON" -d "$3"
    else
        curl -i -sS -u "$AUTH" -X "$method" "$BASE$path"
    fi
}

# req_s — то же без заголовков ответа, удобно для разбора id.
req_s() {
    local method=$1 path=$2
    if [ $# -ge 3 ]; then
        curl -fsS -u "$AUTH" -X "$method" "$BASE$path" -H "$JSON" -d "$3"
    else
        curl -fsS -u "$AUTH" -X "$method" "$BASE$path"
    fi
}

# anon — запрос без заголовка Authorization (регистрация, ping).
anon() {
    local method=$1 path=$2
    if [ $# -ge 3 ]; then
        curl -i -sS -X "$method" "$BASE$path" -H "$JSON" -d "$3"
    else
        curl -i -sS -X "$method" "$BASE$path"
    fi
}

new_id() {
    grep -o '"id":"[0-9a-f-]*"' | sed -n '1p' | cut -d'"' -f4
}

expect_status() {
    local expected=$1 response status
    shift
    response=$("$@") || return 1
    printf '%s\n' "$response"
    read -r _ status _ <<< "$response"
    if [[ "$status" != "$expected" ]]; then
        printf 'Ожидался HTTP %s, получен %s\n' "$expected" "$status" >&2
        return 1
    fi
}

echo "ALICE=$ALICE BOB=$BOB CAROL=$CAROL"

# ---------------------------------------------------------------- аутентификация
section "ping доступен без аутентификации"
expect_status 200 anon GET /ping

section "ошибка: без учётных данных списки недоступны (401)"
expect_status 401 anon GET /characters

section "регистрация alice, bob и carol"
expect_status 201 anon POST /auth/register "{\"username\":\"$ALICE\",\"password\":\"$PASS\"}"
expect_status 201 anon POST /auth/register "{\"username\":\"$BOB\",\"password\":\"$PASS\"}"
expect_status 201 anon POST /auth/register "{\"username\":\"$CAROL\",\"password\":\"$PASS\"}"

section "ошибка: логин уже занят (без учёта регистра) (409)"
expect_status 409 anon POST /auth/register "{\"username\":\"${ALICE^^}\",\"password\":\"$PASS\"}"

section "ошибка: короткий пароль (400)"
expect_status 400 anon POST /auth/register "{\"username\":\"short_$SUFFIX\",\"password\":\"short\"}"

section "ошибка: числовой пароль (400)"
expect_status 400 anon POST /auth/register "{\"username\":\"number_$SUFFIX\",\"password\":12345678}"

section "ошибка: недопустимые символы в логине (400)"
expect_status 400 anon POST /auth/register "{\"username\":\"bad login $SUFFIX\",\"password\":\"$PASS\"}"

section "вход под alice: /auth/me"
AUTH="$ALICE:$PASS"
expect_status 200 req GET /auth/me

section "ошибка: неверный пароль (401)"
expect_status 401 curl -isS -u "$ALICE:wrong-password" "$BASE/auth/me"

# ------------------------------------------------------ обычный пользователь alice
section "alice создаёт персонажей"
AUTH="$ALICE:$PASS"
WARRIOR=$(req_s POST /characters '{"name":"Артур","kind":"WARRIOR"}' | new_id)
MAGE=$(req_s POST /characters '{"name":"Мерлин","kind":"MAGE"}' | new_id)
echo "WARRIOR=$WARRIOR"
echo "MAGE=$MAGE"

section "список персонажей alice"
expect_status 200 req GET /characters

section "фильтр персонажей по классу"
expect_status 200 req GET "/characters?kind=MAGE"

section "список персонажей с надетым (подробный)"
expect_status 200 req GET "/characters?withItems=true"

section "получение персонажа"
expect_status 200 req GET "/characters/$WARRIOR"

section "изменение персонажа"
expect_status 200 req PUT "/characters/$MAGE" '{"name":"Мерлин Великий","kind":"MAGE","level":5}'

section "ошибки формата не меняют уровень и здоровье персонажа"
before=$(req_s GET "/characters/$MAGE")
expect_status 400 req PUT "/characters/$MAGE" '{"name":"Мерлин","kind":"MAGE","level":2.8}'
expect_status 400 req POST "/characters/$MAGE/damage" '{"amount":"30"}'
expect_status 406 curl -isS -u "$AUTH" -X POST "$BASE/characters/$MAGE/damage" \
    -H "$JSON" -H "Accept: application/xml" -d '{"amount":30}'
after=$(req_s GET "/characters/$MAGE")
if [[ "$before" != "$after" ]]; then
    echo "Данные персонажа изменились после отклонённого запроса" >&2
    exit 1
fi

section "создание предметов"
SWORD=$(req_s POST /items '{"name":"Стальной меч","kind":"SWORD","rarity":"COMMON","power":10}' | new_id)
SWORD2=$(req_s POST /items '{"name":"Второй меч","kind":"SWORD","rarity":"RARE","power":15}' | new_id)
STAFF=$(req_s POST /items '{"name":"Посох","kind":"STAFF","rarity":"EPIC","power":12}' | new_id)
PLATE=$(req_s POST /items '{"name":"Латы","kind":"PLATE","rarity":"RARE","power":8}' | new_id)
POTION1=$(req_s POST /items '{"name":"Зелье лечения","kind":"POTION","rarity":"COMMON","power":40}' | new_id)
POTION2=$(req_s POST /items '{"name":"Большое зелье","kind":"POTION","rarity":"RARE","power":50}' | new_id)
POTION3=$(req_s POST /items '{"name":"Лишнее зелье","kind":"POTION","rarity":"COMMON","power":20}' | new_id)

section "список предметов"
expect_status 200 req GET /items

section "фильтр предметов по типу"
expect_status 200 req GET "/items?kind=POTION"

section "фильтр предметов по редкости"
expect_status 200 req GET "/items?rarity=RARE"

section "фильтр свободных предметов"
expect_status 200 req GET "/items?free=true"

section "список предметов с владельцем (подробный)"
expect_status 200 req GET "/items?withOwner=true"

section "получение предмета"
expect_status 200 req GET "/items/$SWORD"

section "изменение предмета"
expect_status 200 req PUT "/items/$SWORD2" '{"name":"Клинок","rarity":"EPIC","power":14}'

section "экипировка меча воину"
expect_status 200 req POST "/characters/$WARRIOR/equip" "{\"itemId\":\"$SWORD\"}"

section "фильтр занятых предметов"
expect_status 200 req GET "/items?free=false"

section "ошибка: класс не может использовать предмет"
expect_status 409 req POST "/characters/$WARRIOR/equip" "{\"itemId\":\"$STAFF\"}"

section "ошибка: зелье нельзя экипировать"
expect_status 409 req POST "/characters/$WARRIOR/equip" "{\"itemId\":\"$POTION1\"}"

section "ошибка: предмет уже экипирован"
expect_status 409 req POST "/characters/$MAGE/equip" "{\"itemId\":\"$SWORD\"}"

section "экипировка лат воину"
expect_status 200 req POST "/characters/$WARRIOR/equip" "{\"itemId\":\"$PLATE\"}"

section "ошибка: слот уже занят"
expect_status 409 req POST "/characters/$WARRIOR/equip" "{\"itemId\":\"$SWORD2\"}"

section "снятие лат"
expect_status 200 req POST "/characters/$WARRIOR/unequip" '{"slot":"armor"}'

section "ошибка: слот уже пуст"
expect_status 409 req POST "/characters/$WARRIOR/unequip" '{"slot":"armor"}'

section "ошибка: неизвестный слот"
expect_status 400 req POST "/characters/$WARRIOR/unequip" '{"slot":"head"}'

section "урон персонажу"
expect_status 200 req POST "/characters/$WARRIOR/damage" '{"amount":50}'

section "использование зелья"
expect_status 200 req POST "/characters/$WARRIOR/use" "{\"itemId\":\"$POTION1\"}"

section "ошибка: зелье уже использовано"
expect_status 404 req POST "/characters/$WARRIOR/use" "{\"itemId\":\"$POTION1\"}"

section "урон персонажу"
expect_status 200 req POST "/characters/$WARRIOR/damage" '{"amount":20}'

section "зелье восстанавливает здоровье"
expect_status 200 req POST "/characters/$WARRIOR/use" "{\"itemId\":\"$POTION2\"}"

section "ошибка: здоровье уже полное"
expect_status 409 req POST "/characters/$WARRIOR/use" "{\"itemId\":\"$POTION3\"}"

section "ошибка: использовать не зелье"
expect_status 409 req POST "/characters/$WARRIOR/use" "{\"itemId\":\"$SWORD2\"}"

section "экипировка посоха магу"
expect_status 200 req POST "/characters/$MAGE/equip" "{\"itemId\":\"$STAFF\"}"

section "ошибка: смена класса с неподходящим предметом"
expect_status 409 req PUT "/characters/$MAGE" '{"name":"Мерлин","kind":"WARRIOR"}'

section "снятие посоха"
expect_status 200 req POST "/characters/$MAGE/unequip" '{"slot":"weapon"}'

section "создание второго воина для передачи предмета"
RECEIVER=$(req_s POST /characters '{"name":"Ланселот","kind":"WARRIOR"}' | new_id)
echo "RECEIVER=$RECEIVER"

section "передача надетого меча второму воину (операция над двумя объектами)"
expect_status 200 req POST "/characters/$WARRIOR/transfer-item" "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$RECEIVER\"}"

section "персонажи после передачи: у кого какой предмет"
expect_status 200 req GET "/characters?withItems=true"

section "ошибка: повторная передача уже снятого предмета"
expect_status 409 req POST "/characters/$WARRIOR/transfer-item" "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$RECEIVER\"}"

section "ошибка: передача предмета самому себе"
expect_status 400 req POST "/characters/$RECEIVER/transfer-item" "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$RECEIVER\"}"

section "ошибка: получатель не может использовать предмет"
expect_status 409 req POST "/characters/$RECEIVER/transfer-item" "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$MAGE\"}"

section "ошибка: передача свободного предмета"
expect_status 409 req POST "/characters/$WARRIOR/transfer-item" "{\"itemId\":\"$POTION3\",\"toCharacterId\":\"$RECEIVER\"}"

section "ошибка: получатель не найден"
expect_status 404 req POST "/characters/$WARRIOR/transfer-item" "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"unknown-id\"}"

section "ошибка: у получателя занят слот"
RECEIVER2=$(req_s POST /characters '{"name":"Галахад","kind":"WARRIOR"}' | new_id)
SWORD3=$(req_s POST /items '{"name":"Третий меч","kind":"SWORD","rarity":"COMMON","power":9}' | new_id)
req_s POST "/characters/$RECEIVER2/equip" "{\"itemId\":\"$SWORD3\"}" > /dev/null
expect_status 409 req POST "/characters/$RECEIVER/transfer-item" "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$RECEIVER2\"}"

section "передача меча обратно воину"
expect_status 200 req POST "/characters/$RECEIVER/transfer-item" "{\"itemId\":\"$SWORD\",\"toCharacterId\":\"$WARRIOR\"}"

section "смена класса после снятия"
expect_status 200 req PUT "/characters/$MAGE" '{"name":"Мерлин","kind":"WARRIOR"}'

section "ошибка: удаление экипированного предмета"
expect_status 409 req DELETE "/items/$SWORD"

section "удаление персонажа (предметы освобождаются)"
expect_status 204 req DELETE "/characters/$WARRIOR"

section "удаление предмета после освобождения"
expect_status 204 req DELETE "/items/$SWORD"

section "удаление свободного предмета"
expect_status 204 req DELETE "/items/$SWORD2"

section "ошибка: зелье поверженному персонажу"
expect_status 200 req POST "/characters/$MAGE/damage" '{"amount":1000}'
expect_status 409 req POST "/characters/$MAGE/use" "{\"itemId\":\"$POTION3\"}"

section "ошибка: персонаж не найден"
expect_status 404 req GET "/characters/unknown-id"

section "ошибка: предмет не найден"
expect_status 404 req GET "/items/unknown-id"

section "ошибка: метод не поддерживается"
expect_status 405 req PATCH "/characters/$MAGE"

section "ошибка: неизвестный путь"
expect_status 404 curl -i -sS -u "$AUTH" "$BASE/unknown"

section "ошибка: неизвестное действие"
expect_status 404 req POST "/characters/$MAGE/fly" '{}'

section "ошибка: битый JSON"
expect_status 400 req POST /characters '{"name":'

section "ошибка: пустое тело"
expect_status 400 req POST /characters ''

section "ошибка: без Content-Type"
expect_status 415 curl -i -sS -u "$AUTH" -X POST "$BASE/characters" -d '{"name":"Без заголовка","kind":"MAGE"}'

section "ошибка: неизвестный класс"
expect_status 400 req POST /characters '{"name":"Робот","kind":"ROBOT"}'

section "ошибка: пустое имя"
expect_status 400 req POST /characters '{"name":"   ","kind":"MAGE"}'

section "ошибка: отрицательный power"
expect_status 400 req POST /items '{"name":"Антимеч","kind":"SWORD","power":-5}'

section "ошибка: неверный фильтр free"
expect_status 400 req GET "/items?free=maybe"

section "ошибка: урон вне диапазона"
expect_status 400 req POST "/characters/$MAGE/damage" '{"amount":0}'

section "ошибка: уровень вне диапазона"
expect_status 400 req PUT "/characters/$MAGE" '{"name":"Мерлин","kind":"MAGE","level":101}'

# ------------------------------------------------- изоляция пользователей
section "bob создаёт своего персонажа"
AUTH="$ALICE:$PASS"
MAGE_BEFORE=$(req_s GET "/characters/$MAGE")
AUTH="$BOB:$PASS"
BOB_CHAR=$(req_s POST /characters '{"name":"Боб-воин","kind":"WARRIOR"}' | new_id)
echo "BOB_CHAR=$BOB_CHAR"

section "ошибка: bob читает чужого персонажа alice (403)"
expect_status 403 req GET "/characters/$MAGE"

section "ошибка: bob меняет чужого персонажа alice (403)"
expect_status 403 req PUT "/characters/$MAGE" '{"name":"Чужой персонаж","kind":"WARRIOR","level":99}'

section "ошибка: bob удаляет чужого персонажа alice (403)"
expect_status 403 req DELETE "/characters/$MAGE"

section "ошибка: bob бьёт чужого персонажа alice (403)"
expect_status 403 req POST "/characters/$MAGE/damage" '{"amount":50}'

section "ошибка: bob читает чужой предмет alice (403)"
expect_status 403 req GET "/items/$STAFF"

section "ошибка: bob удаляет чужой предмет alice (403)"
expect_status 403 req DELETE "/items/$STAFF"

section "ошибка: bob передаёт предмет alice своему персонажу (403)"
AUTH="$ALICE:$PASS"
ALICE_ADMIN_CHAR=$(req_s POST /characters '{"name":"Посол","kind":"WARRIOR"}' | new_id)
ADMIN_SWORD=$(req_s POST /items '{"name":"Меч для подарка","kind":"SWORD","rarity":"COMMON","power":11}' | new_id)
req_s POST "/characters/$ALICE_ADMIN_CHAR/equip" "{\"itemId\":\"$ADMIN_SWORD\"}" > /dev/null
AUTH="$BOB:$PASS"
expect_status 403 req POST "/characters/$ALICE_ADMIN_CHAR/transfer-item" "{\"itemId\":\"$ADMIN_SWORD\",\"toCharacterId\":\"$BOB_CHAR\"}"

section "списки bob не содержат чужих ресурсов alice"
expect_status 200 req GET /characters
expect_status 200 req GET /items

section "данные alice после отказов не изменились"
AUTH="$ALICE:$PASS"
if [[ $(req_s GET "/characters/$MAGE") != "$MAGE_BEFORE" ]]; then
    echo "Персонаж alice изменился после отказа в доступе" >&2
    exit 1
fi
expect_status 200 req GET "/characters/$MAGE"
expect_status 200 req GET "/characters/$ALICE_ADMIN_CHAR"
expect_status 200 req GET "/items/$ADMIN_SWORD"

# -------------------------------------------------------------- роль администратора
section "ошибка: обычный пользователь не видит список пользователей (403)"
AUTH="$CAROL:$PASS"
expect_status 403 req GET /admin/users
CAROL_ID=$(req_s GET /auth/me | new_id)

section "ошибка: обычный пользователь не может изменить администратора (403)"
AUTH="$ADMIN_USER:$ADMIN_PASS"
ADMIN_ID=$(req_s GET /auth/me | new_id)
echo "ADMIN_ID=$ADMIN_ID"
AUTH="$CAROL:$PASS"
expect_status 403 req PATCH "/admin/users/$ADMIN_ID" '{"role":"USER","enabled":false}'

section "ошибка: обычный пользователь не может удалить администратора (403)"
expect_status 403 req DELETE "/admin/users/$ADMIN_ID"

section "данные администратора не изменились"
AUTH="$ADMIN_USER:$ADMIN_PASS"
expect_status 200 req GET /auth/me

section "администратор видит всех пользователей"
expect_status 200 req GET /admin/users

section "carol создаёт свои ресурсы (для каскадного удаления)"
AUTH="$CAROL:$PASS"
CAROL_CHAR=$(req_s POST /characters '{"name":"Кэрол","kind":"MAGE"}' | new_id)
CAROL_ITEM=$(req_s POST /items '{"name":"Посох Кэрол","kind":"STAFF","rarity":"EPIC","power":12}' | new_id)
echo "CAROL_CHAR=$CAROL_CHAR CAROL_ITEM=$CAROL_ITEM"

section "администратор блокирует carol"
AUTH="$ADMIN_USER:$ADMIN_PASS"
echo "CAROL_ID=$CAROL_ID"
expect_status 200 req PATCH "/admin/users/$CAROL_ID" '{"enabled":false}'

section "неверные типы role и enabled отклоняются без изменения учётной записи (400)"
before=$(req_s GET "/admin/users/$CAROL_ID")
expect_status 400 req PATCH "/admin/users/$CAROL_ID" '{"role":1}'
expect_status 400 req PATCH "/admin/users/$CAROL_ID" '{"enabled":2}'
expect_status 400 req PATCH "/admin/users/$CAROL_ID" '{"role":"ADMIN","enabled":"true"}'
expect_status 400 req PATCH "/admin/users/$CAROL_ID" '{"role":"USER","role":"ADMIN"}'
expect_status 406 curl -isS -u "$AUTH" -X PATCH "$BASE/admin/users/$CAROL_ID" \
    -H "$JSON" -H "Accept: application/xml" -d '{"role":"ADMIN","enabled":true}'
after=$(req_s GET "/admin/users/$CAROL_ID")
if [[ "$before" != "$after" ]]; then
    echo "Данные carol изменились после отклонённого PATCH" >&2
    exit 1
fi

section "ошибка: заблокированная carol не входит (401)"
expect_status 401 curl -isS -u "$CAROL:$PASS" "$BASE/auth/me"

section "администратор разблокирует carol"
expect_status 200 req PATCH "/admin/users/$CAROL_ID" '{"enabled":true}'

section "администратор назначает carol администратором"
expect_status 200 req PATCH "/admin/users/$CAROL_ID" '{"role":"ADMIN"}'

section "carol как администратор получает доступ к списку пользователей"
AUTH="$CAROL:$PASS"
expect_status 200 req GET /admin/users

section "администратор возвращает carol роль USER"
AUTH="$ADMIN_USER:$ADMIN_PASS"
expect_status 200 req PATCH "/admin/users/$CAROL_ID" '{"role":"USER"}'

section "после смены роли carol теряет доступ к списку пользователей (403)"
expect_status 403 curl -isS -u "$CAROL:$PASS" "$BASE/admin/users"

section "ошибка: администратор не может заблокировать сам себя (409)"
expect_status 409 req PATCH "/admin/users/$ADMIN_ID" '{"enabled":false}'

section "ошибка: администратор не может удалить сам себя (409)"
expect_status 409 req DELETE "/admin/users/$ADMIN_ID"

section "администратор читает чужого персонажа и предмет"
expect_status 200 req GET "/characters/$MAGE"
expect_status 200 req GET "/items/$STAFF"

section "администратор передаёт предмет alice персонажу bob (владение переходит bob)"
AUTH="$BOB:$PASS"
expect_status 403 req GET "/items/$ADMIN_SWORD"
AUTH="$ADMIN_USER:$ADMIN_PASS"
expect_status 200 req POST "/characters/$ALICE_ADMIN_CHAR/transfer-item" "{\"itemId\":\"$ADMIN_SWORD\",\"toCharacterId\":\"$BOB_CHAR\"}"

section "после передачи предмет принадлежит bob, alice его не видит"
AUTH="$ALICE:$PASS"
expect_status 403 req GET "/items/$ADMIN_SWORD"
AUTH="$BOB:$PASS"
expect_status 200 req GET "/items/$ADMIN_SWORD"

section "администратор удаляет carol — её ресурсы удаляются каскадом"
AUTH="$ADMIN_USER:$ADMIN_PASS"
expect_status 204 req DELETE "/admin/users/$CAROL_ID"
expect_status 404 req GET "/characters/$CAROL_CHAR"
expect_status 404 req GET "/items/$CAROL_ITEM"

section "ошибка: администратор не может изменить несуществующего пользователя (404)"
expect_status 404 req PATCH "/admin/users/00000000-0000-0000-0000-000000000000" '{"enabled":false}'

echo "Все проверки API пройдены."
