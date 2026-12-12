"""Postman-коллекция ЛР 10 (бронирование, штрафы, журнал действий, качество, документация, демонстрация).

Приложение — контейнер docker compose (профиль prod), окружение «Library Lab10».
Запуск: python3 postman/tools/gen_lab10.py postman/lab10 [--env]
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from pmlib import codes, collection, container_env, dotenv, env_file, folder, has, hasnt, req, save, script, write

out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)

if "--env" in sys.argv:
    e = dotenv(Path(__file__).parents[2] / ".env")
    c = container_env("library-lab10-demo-app-1")
    env_file(out.parent, "Library Lab10", f"http://localhost:{e.get('APP_PORT', '8080')}", c["ADMIN_USERNAME"], c["ADMIN_PASSWORD"],
             promUrl=f"http://localhost:{e.get('PROMETHEUS_PORT', '9090')}",
             grafanaUrl=f"http://localhost:{e.get('GRAFANA_PORT', '3000')}")

PASS = "Lab10pass123"
FINES_USER = "lab10_fines"      # постоянный читатель для штрафов: просроченную выдачу ему создаёт команда psql
FINES_ISBN = "9789990010101"     # постоянная книга для штрафов
PSQL = ("docker compose exec -T db psql -U library -d library -c \"INSERT INTO loans (book_isbn, card_number, issued_on, due_on) "
        f"SELECT '{FINES_ISBN}', card_number, CURRENT_DATE - 25, CURRENT_DATE - 11 FROM users WHERE username = '{FINES_USER}'\"")

problem = "pm.test('ProblemDetail', () => pm.expect(pm.response.headers.get('Content-Type')).to.include('problem+json'));"
request_id = "pm.test('requestId в ProblemDetail', () => pm.expect(pm.response.json()).to.have.property('requestId'));"


def isbn_pre(var, prefix):
    return [f"pm.collectionVariables.set('{var}', '{prefix}' + pm.collectionVariables.get('runId') + String(Math.floor(Math.random()*10000)).padStart(4,'0'));"]


def detail(text):
    return f"pm.test('detail: «{text}»', () => pm.expect(pm.response.json().detail).to.include({text!r}));"


def book(n, var, prefix, title, copies=1, desc="Уникальный ISBN на прогон."):
    return req(n, "POST", "/api/books", desc, pre=isbn_pre(var, prefix),
               body={"isbn": "{{" + var + "}}", "title": title, "authors": ["Автор ЛР10"], "year": 2024, "copies": copies},
               tests=[codes(201)])


def issue(n, card, isbn, code, desc, var=None, tests=()):
    t = [codes(code), *tests]
    if var:
        t.append(save(var, "pm.response.json().id"))
    return req(n, "POST", "/api/loans", desc, body={"cardNumber": "{{" + card + "}}", "isbn": "{{" + isbn + "}}"}, tests=t)


def user(n, who, username, category, token_var, card_var, codes_ok=(201,)):
    return [
        req(f"{n}a Регистрация: {who}", "POST", "/api/auth/register", f"Читатель категории {category}.", anon=True,
            body={"username": username, "password": PASS, "fullName": f"Читатель ЛР10 ({who})", "category": category},
            tests=[codes(*codes_ok)]),
        req(f"{n}b Вход: {who}", "POST", "/api/auth/login", "Токен READER; номер билета — из GET /api/me.", anon=True,
            body={"username": username, "password": PASS},
            tests=[codes(200), save(token_var, "pm.response.json().accessToken"),
                   "pm.sendRequest({url: pm.variables.replaceIn('{{baseUrl}}/api/me'), header: {Authorization: 'Bearer ' + pm.response.json().accessToken}},",
                   f"  (e, r) => pm.collectionVariables.set('{card_var}', r.json().cardNumber));"]),
    ]


def web_login(n, who, username, password):
    return [
        req(f"{n}a Страница входа ({who})", "GET", "/login", "CSRF-токен из скрытого поля сохраняет скрипт коллекции.",
            tests=[codes(200), *has('name="_csrf"')]),
        req(f"{n}b Вход формой: {who}", "POST", "/login", "formLogin: 302 не на /login?error.",
            form={"username": username, "password": password, "_csrf": "{{csrf}}"}, no_redirect=True,
            tests=[codes(302), "pm.test('вход успешен', () => pm.expect(pm.response.headers.get('Location')).to.not.include('error'));"]),
    ]


def reservation_of(isbn_var, status):
    """GET /api/me/reservations: бронь на книгу isbn_var в статусе status."""
    return [codes(200),
            f"const r = pm.response.json().find(x => x.isbn === pm.collectionVariables.get('{isbn_var}'));",
            f"pm.test('бронь в статусе {status}', () => pm.expect(r && r.status).to.eql('{status}'));"]


def audit_find(action, entity_expr):
    return [codes(200),
            f"const want = String({entity_expr});",
            f"pm.test('есть запись {action} про ' + want, () => pm.expect(pm.response.json().content.some(a => a.action === '{action}' && a.entityId === want)).to.be.true);"]


limit_steps = []
for i in range(1, 5):
    limit_steps += [book(f"1.{17 + 2 * i} Книга для лимита №{i}", f"lim{i}Isbn", f"978{i}", f"Лимит {i} ЛР10 {{{{runId}}}}"),
                    issue(f"1.{18 + 2 * i} Её экземпляр — читателю A", "readerACard", f"lim{i}Isbn", 201, "Свободных нет — можно бронировать.")]
limit_steps += [req(f"1.{26 + i} B бронирует книгу №{i} → 201", "POST", "/api/me/reservations", f"Активных броней у B: {i}.",
                    token="readerBToken", body={"isbn": "{{lim%dIsbn}}" % i}, tests=[codes(201)]) for i in range(1, 4)]

col = collection(
    "Library — ЛР 10 (задания 1–6)",
    "Запросы по заданиям ЛР 10 к контейнеру docker compose ({{baseUrl}}, профиль prod). Bearer {{adminToken}} — на уровне коллекции, "
    "у запросов читателей и библиотекаря свои токены. Перед папкой «Задание 2» один раз выполни команду из её описания "
    "(создаёт просроченную выдачу в БД: через API выдать книгу «в прошлом» нельзя). Запускать целиком (Run collection).",
    ["libToken", "readerAToken", "readerACard", "readerBToken", "readerBCard", "finesToken", "finesCard", "csrf",
     "resIsbn", "res2Isbn", "loanA", "loanB", "resB", "resB2", "lateLoan", "fineId", "fineAmount", "auditBefore",
     *[f"lim{i}Isbn" for i in range(1, 5)]],
    extra_events=[script("test",
        "const html = pm.response.text();",
        "const m = html.match(/<meta name=\"_csrf\" content=\"([^\"]+)\"/) || html.match(/name=\"_csrf\" value=\"([^\"]+)\"/);",
        "if (m) pm.collectionVariables.set('csrf', m[1]);")],
    items=[
        folder("0. Подготовка",
               "Токен админа, библиотекарь, читатели A (TEACHER, лимит 10 выдач) и B (STUDENT), постоянный читатель lab10_fines и книга для штрафов.",
            req("00 Вход админа", "POST", "/api/auth/login", "Токен ADMIN (логин и пароль из окружения).", anon=True,
                body={"username": "{{adminUsername}}", "password": "{{adminPassword}}"},
                tests=[codes(200), save("adminToken", "pm.response.json().accessToken")]),
            req("01 Библиотекарь", "POST", "/api/admin/librarians", "Им отмечаем оплату штрафа и смотрим очереди.",
                body={"username": "lib10_{{runId}}", "password": PASS}, tests=[codes(201)]),
            req("02 Вход библиотекаря", "POST", "/api/auth/login", "Токен LIBRARIAN.", anon=True,
                body={"username": "lib10_{{runId}}", "password": PASS}, tests=[codes(200), save("libToken", "pm.response.json().accessToken")]),
            *user("03", "читатель A", "lab10_a_{{runId}}", "TEACHER", "readerAToken", "readerACard"),
            *user("04", "читатель B", "lab10_b_{{runId}}", "STUDENT", "readerBToken", "readerBCard"),
            *user("05", "читатель для штрафов", FINES_USER, "STUDENT", "finesToken", "finesCard", codes_ok=(201, 409)),
            req("06 Книга для штрафов (постоянная)", "POST", "/api/books", "ISBN фиксирован: на него ссылается команда psql из задания 2. 409 — уже есть.",
                body={"isbn": FINES_ISBN, "title": "Штрафная книга", "authors": ["Автор ЛР10"], "year": 2020, "copies": 5},
                tests=[codes(201, 409)]),
        ),
        folder("Задание 1. Бронирование книг",
               "ReservationService: бронь только при нехватке свободных экземпляров, ≤ 1 активной на книгу и ≤ 3 всего; очередь по времени создания; "
               "при возврате экземпляр закрепляется (HELD) за первым в очереди на app.reservations.hold-days=3 дня, выдать другому нельзя; "
               "уведомление ReservationNotifier → /user/queue/notifications (AFTER_COMMIT); ReservationExpiryJob (cron app.reservations.expiry-cron) "
               "снимает истёкшие закрепления и передаёт книгу следующему. Уведомление видно в браузере на /me/loans читателя B во время 1.8 "
               "(Runner WebSocket не проверяет). Тесты: ReservationServiceTest (правила), ReservationIntegrationTest (возврат — закрепление — выдача).",
            book("1.0 Книга с одним экземпляром", "resIsbn", "9789", "Бронь ЛР10 {{runId}}"),
            req("1.1 Бронь при свободном экземпляре → 409", "POST", "/api/me/reservations", "Бронировать можно только книгу без свободных экземпляров.",
                token="readerBToken", body={"isbn": "{{resIsbn}}"}, tests=[codes(409), problem]),
            issue("1.2 Выдача последнего экземпляра читателю A", "readerACard", "resIsbn", 201, "Свободных экземпляров больше нет.", var="loanA"),
            req("1.3 Читатель B бронирует → 201, место 1", "POST", "/api/me/reservations", "Бронь WAITING, position = 1 в очереди.",
                token="readerBToken", body={"isbn": "{{resIsbn}}"},
                tests=[codes(201), save("resB", "pm.response.json().id"),
                       "pm.test('WAITING, position 1', () => { const r = pm.response.json(); pm.expect(r.status).to.eql('WAITING'); pm.expect(r.position).to.eql(1); });"]),
            req("1.4 Вторая бронь той же книги → 409", "POST", "/api/me/reservations", "Не более одной активной брони на книгу.",
                token="readerBToken", body={"isbn": "{{resIsbn}}"}, tests=[codes(409), problem, detail("уже есть активная бронь")]),
            req("1.5 Бронь книги, которая у тебя на руках → 409", "POST", "/api/me/reservations", "Читатель A держит книгу — бронировать её ему незачем.",
                token="readerAToken", body={"isbn": "{{resIsbn}}"}, tests=[codes(409), detail("уже у вас на руках")]),
            req("1.6 Библиотекарь видит очередь книги", "GET", "/api/reservations?isbn={{resIsbn}}", "GET /api/reservations?isbn= — очередь по времени создания.",
                token="libToken",
                tests=[codes(200), "const q = pm.response.json();",
                       "pm.test('в очереди читатель B первым', () => { pm.expect(q[0].cardNumber).to.eql(pm.collectionVariables.get('readerBCard')); pm.expect(q[0].position).to.eql(1); });"]),
            req("1.7 Читатель не видит очереди → 403", "GET", "/api/reservations?isbn={{resIsbn}}", "Очереди — только LIBRARIAN и ADMIN.",
                token="readerBToken", tests=[codes(403), problem]),
            req("1.8 Возврат → закрепление за B", "POST", "/api/loans/{{loanA}}/return",
                "Экземпляр не становится свободным: он закреплён (HELD) за первым в очереди. После коммита B получает уведомление в WebSocket.",
                tests=[codes(200)]),
            req("1.9 Бронь B: HELD до даты", "GET", "/api/me/reservations", "heldUntil = день возврата + 2 (всего 3 дня).",
                token="readerBToken", tests=[*reservation_of("resIsbn", "HELD"),
                    "pm.test('heldUntil задан', () => pm.expect(r.heldUntil).to.be.a('string'));"]),
            issue("1.10 Выдача закреплённой книги другому (A) → 409", "readerACard", "resIsbn", 409,
                  "Свободные экземпляры закреплены за очередью броней.", tests=[problem, detail("закреплены")]),
            issue("1.11 Выдача тому, за кем закреплена (B) → 201", "readerBCard", "resIsbn", 201, "Читатель из очереди получает книгу.", var="loanB"),
            req("1.12 Бронь B выполнена (FULFILLED)", "GET", "/api/me/reservations", "После выдачи бронь закрывается.",
                token="readerBToken", tests=reservation_of("resIsbn", "FULFILLED")),
            book("1.13 Вторая книга (для отмены брони)", "res2Isbn", "9788", "Отмена ЛР10 {{runId}}"),
            issue("1.14 Её единственный экземпляр — читателю A", "readerACard", "res2Isbn", 201, "Чтобы B мог забронировать."),
            req("1.15 B бронирует вторую книгу", "POST", "/api/me/reservations", "Новая бронь WAITING.", token="readerBToken",
                body={"isbn": "{{res2Isbn}}"}, tests=[codes(201), save("resB2", "pm.response.json().id")]),
            req("1.16 Чужую бронь отменить нельзя → 404", "DELETE", "/api/me/reservations/{{resB2}}", "Читатель A не видит брони B: 404 (чужие id не раскрываются).",
                token="readerAToken", tests=[codes(404), problem]),
            req("1.17 B отменяет свою бронь", "DELETE", "/api/me/reservations/{{resB2}}", "Статус CANCELLED.", token="readerBToken",
                tests=[codes(200), "pm.test('CANCELLED', () => pm.expect(pm.response.json().status).to.eql('CANCELLED'));"]),
            req("1.18 Повторная отмена → 409", "DELETE", "/api/me/reservations/{{resB2}}", "Бронь уже не активна.", token="readerBToken",
                tests=[codes(409), detail("уже не активна")]),
            *limit_steps,
            req("1.30 Четвёртая активная бронь → 409", "POST", "/api/me/reservations", "Не более трёх активных броней всего.",
                token="readerBToken", body={"isbn": "{{lim4Isbn}}"}, tests=[codes(409), detail("больше 3")]),
        ),
        folder("Задание 2. Штрафы за просрочку",
               "Перед запуском папки создай просроченную выдачу (из каталога library/, стек docker compose ЛР 10):\n\n" + PSQL + "\n\n"
               "Если стек запущен с другим именем проекта, укажи его: docker compose -p library-lab10-demo exec … "
               "При возврате с просрочкой FineService начисляет штраф = дни × ставка категории (ReaderCategory: STUDENT 5.00, TEACHER 3.00, GUEST 10.00 сом), "
               "numeric(10,2) / BigDecimal. Шестое правило выдачи: неоплаченный штраф → 409. Оплату отмечает библиотекарь. "
               "Отчёт /api/reports/fines?year= — SQL с GROUP BY по месяцам. Тесты: FineServiceTest, FineIntegrationTest.",
            req("2.1 Просроченная выдача читателя (после команды psql)", "GET", "/api/me/loans",
                "Ищем активную просроченную выдачу lab10_fines. Если её нет — сначала выполни команду из описания папки.", token="finesToken",
                tests=[codes(200), "const l = pm.response.json().find(x => !x.returnedOn && x.overdue);",
                       "pm.test('есть просроченная выдача (иначе выполни команду psql из описания папки)', () => pm.expect(l).to.be.an('object'));",
                       "if (l) pm.collectionVariables.set('lateLoan', l.id);"]),
            req("2.2 Возврат с просрочкой", "POST", "/api/loans/{{lateLoan}}/return", "В той же транзакции начисляется штраф.", tests=[codes(200)]),
            req("2.3 Читатель видит штраф", "GET", "/api/me/fines", "Сумма = daysOverdue × 5.00 (STUDENT), не оплачен.", token="finesToken",
                tests=[codes(200), "const f = pm.response.json().find(x => x.loanId == pm.collectionVariables.get('lateLoan'));",
                       "pm.test('штраф за эту выдачу', () => pm.expect(f).to.be.an('object'));",
                       "pm.test('не оплачен', () => pm.expect(f.paid).to.eql(false));",
                       "pm.test(`сумма ${f.amount} = ${f.daysOverdue} дн. × 5.00`, () => pm.expect(Number(f.amount)).to.eql(f.daysOverdue * 5));",
                       "pm.collectionVariables.set('fineId', f.id); pm.collectionVariables.set('fineAmount', f.amount);"]),
            issue("2.4 Шестое правило: выдача при неоплаченном штрафе → 409", "finesCard", "res2Isbn", 409, "Книгу не выдают, пока штраф не оплачен.",
                  tests=[problem, detail("штраф")]),
            req("2.5 Библиотекарь видит неоплаченные штрафы читателя", "GET", "/api/fines?cardNumber={{finesCard}}&unpaid=true", "Фильтры cardNumber и unpaid.",
                token="libToken", tests=[codes(200), "pm.test('есть наш штраф', () => pm.expect(pm.response.json().map(f => f.id)).to.include(Number(pm.collectionVariables.get('fineId'))));"]),
            req("2.6 Читатель сам «оплатить» не может → 403", "POST", "/api/fines/{{fineId}}/pay", "Оплату отмечает только библиотекарь.",
                token="finesToken", tests=[codes(403), problem]),
            req("2.7 Библиотекарь отмечает оплату", "POST", "/api/fines/{{fineId}}/pay", "paid=true, paidOn — сегодня.", token="libToken",
                tests=[codes(200), "pm.test('оплачен', () => { const f = pm.response.json(); pm.expect(f.paid).to.eql(true); pm.expect(f.paidOn).to.be.a('string'); });"]),
            req("2.8 Повторная оплата → 409", "POST", "/api/fines/{{fineId}}/pay", "Штраф уже оплачен.", token="libToken", tests=[codes(409), problem]),
            req("2.9 Несуществующий штраф → 404", "POST", "/api/fines/999999999/pay", "ProblemDetail 404.", token="libToken", tests=[codes(404), problem]),
            issue("2.10 После оплаты штраф выдаче не мешает", "finesCard", "res2Isbn", 409,
                  "Книга res2 занята — отказ 409 теперь из-за экземпляров, а не из-за штрафа (сравни с 2.4).",
                  tests=["pm.test('отказ не из-за штрафа', () => pm.expect(pm.response.json().detail).to.not.include('штраф'));"]),
            req("2.11 Отчёт по штрафам за год", "GET", "/api/reports/fines?year={{year}}",
                "12 месяцев: начислено и оплачено, итоги за год (SQL UNION ALL + GROUP BY по месяцам).", token="libToken",
                pre=["pm.variables.set('year', new Date().getFullYear());"],
                tests=[codes(200), "const r = pm.response.json();",
                       "pm.test('12 месяцев', () => pm.expect(r.months).to.have.length(12));",
                       "pm.test('итоги ≥ нашего штрафа', () => { pm.expect(Number(r.totalAccrued)).to.be.at.least(Number(pm.collectionVariables.get('fineAmount'))); pm.expect(Number(r.totalPaid)).to.be.at.least(Number(pm.collectionVariables.get('fineAmount'))); });"]),
            req("2.12 Год вне диапазона → 400", "GET", "/api/reports/fines?year=1999", "Допустимы 2000–2100.", token="libToken", tests=[codes(400), problem]),
        ),
        folder("Задание 3. Журнал действий",
               "AuditService пишет в audit_log (V10) с Propagation.MANDATORY — только внутри транзакции действия: откат действия откатывает и запись. "
               "Действия: BOOK_CREATED, BOOK_UPDATED, BOOK_DELETED, LOAN_ISSUED, LOAN_RETURNED, FINE_PAID, USER_CREATED. "
               "GET /api/admin/audit: фильтры username, action, from, to (даты включительно), page, size ≤ 100. Страница /admin/audit для ADMIN. Тест: AuditIntegrationTest.",
            req("3.1 BOOK_CREATED нашей книги", "GET", "/api/admin/audit?action=BOOK_CREATED&size=50", "Создание книги в 1.0 записано в журнал.",
                tests=audit_find("BOOK_CREATED", "pm.collectionVariables.get('resIsbn')")),
            req("3.2 LOAN_ISSUED и LOAN_RETURNED по пользователю", "GET", "/api/admin/audit?username={{adminUsername}}&size=100",
                "Фильтр по пользователю: выдача и возврат из задания 1 (их делал админ).",
                tests=[*audit_find("LOAN_ISSUED", "pm.collectionVariables.get('loanA')"),
                       "pm.test('есть LOAN_RETURNED', () => pm.expect(pm.response.json().content.some(a => a.action === 'LOAN_RETURNED' && a.entityId === want)).to.be.true);",
                       "pm.test('все записи этого пользователя', () => pm.expect(pm.response.json().content.every(a => a.username === pm.environment.get('adminUsername'))).to.be.true);"]),
            req("3.3 FINE_PAID", "GET", "/api/admin/audit?action=FINE_PAID&size=50", "Оплата штрафа из 2.7, автор — библиотекарь.",
                tests=[*audit_find("FINE_PAID", "pm.collectionVariables.get('fineId')"),
                       "pm.test('отметил библиотекарь', () => pm.expect(pm.response.json().content.find(a => a.entityId === want).username).to.eql('lib10_' + pm.collectionVariables.get('runId')));"]),
            req("3.4 USER_CREATED при регистрации", "GET", "/api/admin/audit?action=USER_CREATED&size=50", "Регистрация читателя B.",
                tests=audit_find("USER_CREATED", "'lab10_b_' + pm.collectionVariables.get('runId')")),
            req("3.5 Период и пагинация", "GET", "/api/admin/audit?from={{today}}&to={{today}}&page=0&size=2",
                "Только сегодняшние записи, по 2 на странице, новые сверху.", pre=["pm.variables.set('today', new Date().toLocaleDateString('sv'));"],
                tests=[codes(200), "const p = pm.response.json();",
                       "pm.test('2 записи на странице', () => pm.expect(p.content).to.have.length(2));",
                       "pm.test('всего больше страницы', () => pm.expect(p.totalElements).to.be.above(2));",
                       "pm.test('новые сверху', () => pm.expect(p.content[0].createdAt >= p.content[1].createdAt).to.be.true);"]),
            req("3.6 Счётчик LOAN_ISSUED до отказа", "GET", "/api/admin/audit?action=LOAN_ISSUED&size=1", "Запоминаем totalElements.",
                tests=[codes(200), "pm.collectionVariables.set('auditBefore', pm.response.json().totalElements);"]),
            issue("3.7 Отклонённая выдача (409)", "readerACard", "resIsbn", 409, "Транзакция откатывается — записи LOAN_ISSUED быть не должно."),
            req("3.8 Отменённое действие не попало в журнал", "GET", "/api/admin/audit?action=LOAN_ISSUED&size=1", "totalElements не изменился.",
                tests=[codes(200), "pm.test('записей столько же', () => pm.expect(pm.response.json().totalElements).to.eql(Number(pm.collectionVariables.get('auditBefore'))));"]),
            req("3.9 Неизвестное действие → 400", "GET", "/api/admin/audit?action=HACKED", "Ошибка преобразования параметра — ProblemDetail 400.",
                tests=[codes(400), problem]),
            req("3.10 size > 100 → 400", "GET", "/api/admin/audit?size=500", "Ограничение размера страницы.", tests=[codes(400), problem]),
            req("3.11 Библиотекарю журнал закрыт → 403", "GET", "/api/admin/audit", "/api/admin/** — только ADMIN.", token="libToken", tests=[codes(403), problem]),
            *web_login("3.12", "админ", "{{adminUsername}}", "{{adminPassword}}"),
            req("3.13 Страница журнала с фильтром", "GET", "/admin/audit?action=BOOK_CREATED",
                "Веб-страница администратора: форма фильтров (пользователь, действие, период) и таблица.",
                tests=[codes(200), *has('name="username"', 'name="action"', 'name="from"', 'name="to"', "BOOK_CREATED")]),
        ),
        folder("Задание 4. Качество кода",
               "./mvnw verify — 381 тест, JaCoCo: строки 90,9 % при пороге 70 % (target/site/jacoco/index.html); компиляция с -Xlint:all без предупреждений; "
               "пакеты entity, repository, service, web, config; контроллеры ходят только в сервисы. Здесь — ошибки новых эндпоинтов в формате ProblemDetail с requestId.",
            req("4.1 Некорректный ISBN брони → 400", "POST", "/api/me/reservations", "Валидация тела запроса.", token="readerBToken",
                body={"isbn": "123"}, tests=[codes(400), problem, request_id]),
            req("4.2 Отчёт штрафов без year → 400", "GET", "/api/reports/fines", "Обязательный параметр.", token="libToken",
                tests=[codes(400), problem, request_id]),
            req("4.3 id брони не число → 400", "DELETE", "/api/me/reservations/abc", "Ошибка типа параметра пути.", token="readerBToken",
                tests=[codes(400), problem, request_id]),
            req("4.4 Без токена → 401 ProblemDetail", "GET", "/api/me/fines", "Отказ Spring Security тоже в формате ProblemDetail.", anon=True,
                tests=[codes(401), problem, request_id]),
        ),
        folder("Задание 5. Документация",
               "library/README.md: назначение и функции, технологии и версии, схема слоёв и БД (mermaid), запуск docker compose up и все переменные, "
               "демо-учётки (профиль demo: SPRING_PROFILES_ACTIVE=prod,demo) и примеры запросов, роли и права. "
               "Полные примеры — docs/lab10/API_EXAMPLES.md. Здесь проверяются утверждения README про доступ и профиль.",
            req("5.1 Каталог открыт без токена (README: роли)", "GET", "/api/books?size=1", "GET /api/books — всем.", anon=True,
                tests=[codes(200), "pm.test('страница книг', () => pm.expect(pm.response.json()).to.include.keys('content', 'totalElements'));"]),
            req("5.2 Swagger в prod выключен (README: адреса)", "GET", "/v3/api-docs", "В контейнере профиль prod: описание API отключено → 404.", anon=True,
                tests=[codes(404)]),
        ),
        folder("Задание 6. Демонстрация",
               "Полный сценарий — docs/lab10/demo.sh и раздел «Сценарий проверки лабы» README: docker compose up --build на пустой БД → регистрация, вход → книга "
               "с обложкой и Open Library → выдача, бронь, возврат, закрепление с уведомлением → просрочка, штраф, отказ, оплата → отчёты, журнал, метрики, health. "
               "Папки 1–3 этой коллекции проходят этот сценарий через API; здесь — веб-страницы читателя, отчёты и метрики. "
               "Actuator в prod на порту 9091 внутри сети, поэтому состояние и метрики смотрим через Prometheus.",
            *web_login("6.1", "читатель B", "lab10_b_{{runId}}", PASS),
            req("6.2 Карточка недоступной книги: кнопка «Забронировать»", "GET", "/books/{{lim4Isbn}}",
                "Свободных экземпляров нет, брони у B на неё нет (упёрся в лимит) — кнопка видна.",
                tests=[codes(200), *has("Забронировать")]),
            req("6.3 «Мои книги»: выдачи и брони", "GET", "/me/loans", "Книга из очереди выдана B, брони WAITING на книги лимита.",
                tests=[codes(200), *has("<h1>Мои книги</h1>", "Бронь ЛР10", "Лимит 1 ЛР10")]),
            *web_login("6.4", "читатель со штрафом", FINES_USER, PASS),
            req("6.5 «Мои книги»: оплаченный штраф", "GET", "/me/loans", "Раздел штрафов с суммой и датой оплаты.",
                tests=[codes(200), *has("Штрафная книга"), *hasnt("Штрафов нет.")]),
            req("6.6 Отчёт: популярные книги", "GET", "/api/reports/top", "Отчёты через API.", token="libToken", tests=[codes(200)]),
            req("6.7 Prometheus: приложение up", "GET", "{{promUrl}}/api/v1/query?query=up{job=\"library\"}", "Prometheus опрашивает app:9091 — значит, приложение здорово.",
                anon=True, tests=[codes(200), "pm.test('up = 1', () => pm.expect(pm.response.json().data.result[0].value[1]).to.eql('1'));"]),
            req("6.8 Prometheus: выдачи по категориям", "GET", "{{promUrl}}/api/v1/query?query=sum by (category) (library_loans_issued_total)",
                "Метрика ЛР 9 (обновляется раз в 15 с).", anon=True,
                tests=[codes(200), "pm.test('есть категории', () => pm.expect(pm.response.json().data.result.length).to.be.above(0));"]),
            req("6.9 Grafana жива", "GET", "{{grafanaUrl}}/api/health", "Панель — в браузере на {{grafanaUrl}}.", anon=True,
                tests=[codes(200), "pm.test('database ok', () => pm.expect(pm.response.json().database).to.eql('ok'));"]),
        ),
    ])

write(out, "Library-Lab10.postman_collection.json", col)
