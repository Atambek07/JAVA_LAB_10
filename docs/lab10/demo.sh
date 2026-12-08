#!/usr/bin/env bash
# ЛР 10, задание 6: сценарий демонстрации через REST API на стеке `docker compose up --build`.
# Запуск из каталога library/:  bash docs/lab10/demo.sh
# Пароль администратора читается из .env и не печатается. Ответы пишутся в stdout (статус + тело).
set -euo pipefail

env_value() { grep -E "^$1=" .env | cut -d= -f2-; }
BASE="${BASE:-http://localhost:$(env_value APP_PORT)}"
ADMIN_USER="$(env_value ADMIN_USERNAME)"
ADMIN_PASS="$(env_value ADMIN_PASSWORD)"
ISBN=9780134685991          # Effective Java, 3rd ed. — есть в Open Library
SUFFIX="${SUFFIX:-$(date +%s | tail -c 5)}"   # уникальные имена при повторном прогоне
PASS=Demo12345

step() { printf '\n===== %s\n' "$*"; }
# call МЕТОД URL [ТОКЕН] [JSON] — печатает «HTTP код» и тело ответа, тело кладёт в $BODY
call() {
  local method=$1 url=$2 token=${3:-} data=${4:-}
  local args=(-s -o /tmp/demo_body -w '%{http_code}' -X "$method" "$BASE$url")
  [[ -n $token ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n $data ]] && args+=(-H 'Content-Type: application/json' -d "$data")
  local code; code=$(curl "${args[@]}")
  BODY=$(cat /tmp/demo_body)
  printf '%s %s → HTTP %s\n%s\n' "$method" "$url" "$code" "$BODY"
}
json() { python3 -c "import sys,json; print(json.load(sys.stdin)$1)" <<<"$BODY"; }
login() { curl -s -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
            -d "{\"username\":\"$1\",\"password\":\"$2\"}" | python3 -c 'import sys,json; print(json.load(sys.stdin)["accessToken"])'; }

# Actuator в профиле prod — на порту управления 9091 внутри сети Compose (на хост не публикуется)
actuator() {  # actuator ПУТЬ [ТОКЕН]
  local auth=(); [[ -n ${2:-} ]] && auth=(--header "Authorization: Bearer $2")
  printf 'GET %s (порт 9091) →\n' "$1"
  docker compose exec -T app wget -q -O - "${auth[@]}" "http://localhost:9091$1" || echo "(wget: ошибка HTTP)"
  echo
}

step "0. Состояние приложения"
docker compose ps --format '{{.Service}}: {{.Status}}'
actuator /actuator/health/readiness

step "1. Регистрация двух читателей, вход администратора, создание и вход библиотекаря"
call POST /api/auth/register "" "{\"username\":\"alice$SUFFIX\",\"password\":\"$PASS\",\"fullName\":\"Алиса Демо\",\"category\":\"STUDENT\"}"
ALICE_CARD=$(json '["cardNumber"]')
call POST /api/auth/register "" "{\"username\":\"bob$SUFFIX\",\"password\":\"$PASS\",\"fullName\":\"Боб Демо\",\"category\":\"GUEST\"}"
BOB_CARD=$(json '["cardNumber"]')
ADMIN=$(login "$ADMIN_USER" "$ADMIN_PASS"); echo "вход администратора: токен получен (${#ADMIN} символов)"
call POST /api/admin/librarians "$ADMIN" "{\"username\":\"librarian$SUFFIX\",\"password\":\"$PASS\"}"
LIB=$(login "librarian$SUFFIX" "$PASS"); echo "вход библиотекаря: токен получен"
ALICE=$(login "alice$SUFFIX" "$PASS"); BOB=$(login "bob$SUFFIX" "$PASS")

step "2. Книга с обложкой и данными Open Library"
call POST /api/books "$LIB" "{\"isbn\":\"$ISBN\",\"title\":\"Effective Java\",\"authors\":[\"Джошуа Блох\"],\"year\":2018,\"copies\":1}"
python3 - <<'PY'
import struct, zlib
def chunk(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
raw = b''.join(b'\x00' + b'\x30\x60\xc0' * 400 for _ in range(600))   # 400×600, синий
png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 400, 600, 8, 2, 0, 0, 0)) \
      + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b'')
open('/tmp/demo_cover.png', 'wb').write(png)
PY
printf 'PUT /api/books/%s/cover → HTTP %s\n' "$ISBN" "$(curl -s -o /dev/null -w '%{http_code}' -X PUT \
  -H "Authorization: Bearer $LIB" -F "file=@/tmp/demo_cover.png;type=image/png" "$BASE/api/books/$ISBN/cover")"
printf 'GET /api/books/%s/cover → HTTP %s\n' "$ISBN" \
  "$(curl -s -o /dev/null -w '%{http_code}, %{content_type}, %{size_download} байт' "$BASE/api/books/$ISBN/cover")"
call GET "/api/books/$ISBN/details"

step "3. Выдача, бронь при нехватке, возврат и закрепление"
call POST /api/loans "$LIB" "{\"cardNumber\":\"$ALICE_CARD\",\"isbn\":\"$ISBN\"}"
LOAN=$(json '["id"]')
call POST /api/loans "$LIB" "{\"cardNumber\":\"$BOB_CARD\",\"isbn\":\"$ISBN\"}"
call POST /api/me/reservations "$BOB" "{\"isbn\":\"$ISBN\"}"
call GET "/api/reservations?isbn=$ISBN" "$LIB"
echo ">>> Для уведомления в реальном времени: откройте $BASE/login, войдите как bob$SUFFIX / $PASS,"
echo ">>> перейдите на «Мои книги» и нажмите Enter здесь (без терминала: DEMO_WAIT=0)."
[[ ${DEMO_WAIT:-1} == 1 && -t 0 ]] && read -r
call POST "/api/loans/$LOAN/return" "$LIB"
call GET /api/me/reservations "$BOB"
call POST /api/loans "$LIB" "{\"cardNumber\":\"$ALICE_CARD\",\"isbn\":\"$ISBN\"}"
call POST /api/loans "$LIB" "{\"cardNumber\":\"$BOB_CARD\",\"isbn\":\"$ISBN\"}"
BOB_LOAN=$(json '["id"]')
call POST "/api/loans/$BOB_LOAN/return" "$LIB"

step "4. Возврат с просрочкой, штраф, отказ в выдаче, оплата"
# выдача «в прошлом»: 25 дней назад со сроком 11 дней назад — просрочка 11 дней. Даты считаются здесь,
# по местному времени (как у приложения, TZ=Asia/Bishkek), а не CURRENT_DATE БД в UTC
ISSUED=$(date -d '-25 days' +%F); DUE=$(date -d '-11 days' +%F)
LATE=$(docker compose exec -T db psql -U "$(env_value POSTGRES_USER)" -d "$(env_value POSTGRES_DB)" -tAc \
  "INSERT INTO loans (book_isbn, card_number, issued_on, due_on) VALUES ('$ISBN', '$ALICE_CARD', '$ISSUED', '$DUE') RETURNING id" | head -1)
echo "выдача №$LATE со сроком 11 дней назад создана в БД"
call POST "/api/loans/$LATE/return" "$LIB"
call GET /api/me/fines "$ALICE"
FINE=$(json '[0]["id"]')
call POST /api/loans "$LIB" "{\"cardNumber\":\"$ALICE_CARD\",\"isbn\":\"$ISBN\"}"
call POST "/api/fines/$FINE/pay" "$ALICE"
call POST "/api/fines/$FINE/pay" "$LIB"
call POST /api/loans "$LIB" "{\"cardNumber\":\"$ALICE_CARD\",\"isbn\":\"$ISBN\"}"
call POST "/api/loans/$(json '["id"]')/return" "$LIB"

step "5. Отчёты, журнал, метрики, состояние"
call GET "/api/reports/fines?year=$(date +%Y)" "$LIB"
call GET "/api/reports/top?n=3" "$LIB"
call GET "/api/admin/audit?size=5" "$ADMIN"
call GET "/api/admin/audit?action=FINE_PAID" "$ADMIN"
call GET /api/admin/audit "$LIB"
actuator "/actuator/metrics/library.loans.rejected?tag=reason:unpaid_fines" "$ADMIN"
actuator /actuator/metrics/library.loans.issued "$ADMIN"
actuator /actuator/metrics/library.loans.active "$ADMIN"
actuator /actuator/health "$ADMIN"
actuator /actuator/info "$ADMIN"
