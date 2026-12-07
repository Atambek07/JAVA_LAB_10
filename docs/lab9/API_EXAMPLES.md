# API_EXAMPLES — ЛР 9: все эндпоинты, Actuator и веб-страницы проекта «Библиотека»

Документ описывает **все** эндпоинты REST API, конечные точки Actuator и веб-страницы проекта на
момент ЛР 9. Разделы 1–16 сняты **2026-12-07** с контейнера, собранного из этого репозитория:
`docker compose up --build` на **пустой БД** (проект Compose `library-lab9`, профиль `prod`,
приложение на хост-порту `8089`, Actuator — на порту управления `9091` внутри сети Compose).
Ответы получены скриптом, который выполнял запросы по порядку, поэтому идентификаторы,
номера билетов и счётчики согласованы между разделами.

Что изменилось по сравнению с ЛР 8 (`docs/lab8/API_EXAMPLES.md`):

- каждый ответ содержит заголовок **`X-Request-Id`** (ЛР 9, задание 7);
- каждый ProblemDetail содержит свойство **`requestId`** — то же значение;
- в профиле `prod` Swagger UI и `/v3/api-docs` выключены (задание 3) — в dev они работают, как раньше;
- новые разделы 15 (`X-Request-Id`), 16 (Actuator), 17 (журнал).

Остальные контракты (пути, тела, коды ответов) ЛР 3–8 **не менялись** — это подтверждают тесты
`SecurityMatrixTest`, `AuthIntegrationTest`, `LibraryApiIntegrationTest`, `WebPagesIntegrationTest`
(все зелёные). Служебные заголовки (`Date`, `Vary`, `Cache-Control`, `X-Frame-Options`,
`X-Content-Type-Options`, `X-XSS-Protection`, `Transfer-Encoding`, `Keep-Alive`, `Connection`)
убраны для краткости; оставлены `Location`, `X-Request-Id`, `Content-Type`, `WWW-Authenticate`,
`Content-Disposition`. Токены сокращены до 20 символов, пароли в командах заменены на `***`.

```bash
B=http://localhost:8089          # APP_PORT из .env, по умолчанию 8080
```

---

## Содержание

1. [Как получить токен и под какой ролью](#1-как-получить-токен-и-под-какой-ролью)
2. [Права доступа](#2-права-доступа)
3. [Аутентификация](#3-аутентификация-apiauth)
4. [Администрирование](#4-администрирование-apiadmin)
5. [Текущий читатель](#5-текущий-читатель-apime)
6. [Книги](#6-книги-apibooks)
7. [Читатели](#7-читатели-apireaders)
8. [Выдачи](#8-выдачи-apiloans)
9. [Отчёты](#9-отчёты-apireports)
10. [Персоны](#10-персоны-apipersons-доп-фича-лр-5-только-admin)
11. [Ошибки 401 и 403](#11-ошибки-401-и-403)
12. [Open Library](#12-лр-7-сведения-open-library)
13. [Обложки и импорт CSV](#13-лр-7-обложки-и-импорт-csv)
14. [Просмотры и файлы отчётов](#14-лр-7-просмотры-и-файлы-отчётов)
15. [ЛР 9: X-Request-Id](#15-лр-9-идентификатор-запроса-x-request-id)
16. [ЛР 9: Actuator](#16-лр-9-actuator-порт-управления-9091)
17. [ЛР 9: журнал запросов](#17-лр-9-журнал-запросов-json-ecs-в-prod)
18. [ЛР 8: веб-страницы](#18-лр-8-веб-страницы-и-кто-их-видит)
19. [ЛР 8: вход, выход, ошибки, CSRF](#19-лр-8-вход-выход-ошибки-csrf)
20. [ЛР 8: каталог, формы, выдачи](#20-лр-8-каталог-формы-выдачи--ответы-страниц-и-htmx)
21. [ЛР 8: WebSocket](#21-лр-8-websocket)

---

## 1. Как получить токен и под какой ролью

### Вход администратора

```bash
curl -i -X POST $B/api/auth/login -H "Content-Type: application/json" -d '{"username": "admin", "password": "***"}'
```

```http
HTTP/1.1 200 
X-Request-Id: 8902280c-fce4-4b08-927b-a4951ad8b56d
Content-Type: application/json

{"accessToken":"eyJhbGciOiJIUzI1NiJ9…","tokenType":"Bearer","expiresIn":900,"refreshToken":"1ZtJF8xj…","refreshExpiresIn":604800}
```


Токен передаётся в заголовке `Authorization: Bearer <accessToken>`, живёт 15 минут
(`app.jwt.access-ttl`). Роль определяет учётная запись: администратор создаётся при первом старте
из `ADMIN_USERNAME`/`ADMIN_PASSWORD`, читатель — `POST /api/auth/register` (раздел 3),
библиотекарь — `POST /api/admin/librarians` (раздел 4).

```bash
ADMIN=$(curl -s -X POST $B/api/auth/login -H "Content-Type: application/json" \
  -d "{\"username\":\"$ADMIN_USERNAME\",\"password\":\"$ADMIN_PASSWORD\"}" | jq -r .accessToken)
curl -H "Authorization: Bearer $ADMIN" $B/api/readers
```

## 2. Права доступа

| Запрос | Аноним | READER | LIBRARIAN | ADMIN |
|---|:-:|:-:|:-:|:-:|
| `/api/auth/register`, `/login`, `/refresh` | ✅ | ✅ | ✅ | ✅ |
| `POST /api/auth/logout` | 401 | ✅ | ✅ | ✅ |
| Swagger UI, `/v3/api-docs/**` (только профиль dev) | ✅ | ✅ | ✅ | ✅ |
| `GET /api/books/**` (в т. ч. `…/details`, `…/cover`) | ✅ | ✅ | ✅ | ✅ |
| `POST /api/books/details/batch` | ✅ | ✅ | ✅ | ✅ |
| `POST/PUT/DELETE /api/books/**` (в т. ч. обложки, импорт CSV) | 401 | 403 | ✅ | ✅ |
| `/api/readers/**` | 401 | 403 | ✅ | ✅ |
| `GET /api/loans/{id}` | 401 | только своя, иначе 403 | ✅ | ✅ |
| остальные `/api/loans/**` | 401 | 403 | ✅ | ✅ |
| `/api/reports/**` | 401 | 403 | ✅ | ✅ |
| `/api/admin/**`, `/api/persons/**` | 401 | 403 | 403 | ✅ |
| `/api/me/**` | 401 | ✅ | 403 | 403 |
| **ЛР 9:** `GET /actuator/health`, `/actuator/health/**` | ✅ статус | ✅ статус | ✅ статус | ✅ с деталями |
| **ЛР 9:** `/actuator/info`, `/actuator/metrics/**` | 401 | 403 | 403 | ✅ |
| **ЛР 9:** `GET /actuator/prometheus` на порту управления 9091 | ✅ | ✅ | ✅ | ✅ |
| **ЛР 9:** `/actuator/prometheus` на основном порту | 401 | 403 | 403 | 404 (не открыт) |
| любой другой путь | 401 | по существованию (404) | … | … |

В профиле prod весь `/actuator/**` живёт только на порту 9091; на порту приложения его нет
(раздел 16, последние два примера).

## 3. Аутентификация `/api/auth/**`

### Регистрация читателя

```bash
curl -i -X POST $B/api/auth/register -H "Content-Type: application/json" -d '{"username": "aibek", "password": "***", "fullName": "Айбек Токтоматов", "category": "STUDENT"}'
```

```http
HTTP/1.1 201 
X-Request-Id: 61e72a7d-5ea5-486b-8f33-45ae73f3d4e2
Location: /api/me
Content-Type: application/json

{"id":2,"username":"aibek","role":"READER","cardNumber":"R-00004"}
```

### Регистрация: слабый пароль → 400

```bash
curl -i -X POST $B/api/auth/register -H "Content-Type: application/json" -d '{"username": "weak", "password": "***", "fullName": "X", "category": "GUEST"}'
```

```http
HTTP/1.1 400 
X-Request-Id: 0b900b05-6ed5-475c-9c2f-a5065f21757f
Content-Type: application/problem+json

{"detail":"Переданные данные не прошли проверку","instance":"/api/auth/register","status":400,"title":"Bad Request","errors":[{"field":"password","message":"Пароль: не менее 8 символов, должен содержать буквы и цифры"}],"requestId":"0b900b05-6ed5-475c-9c2f-a5065f21757f"}
```

### Регистрация: имя занято → 409

```bash
curl -i -X POST $B/api/auth/register -H "Content-Type: application/json" -d '{"username": "aibek", "password": "***", "fullName": "Двойник", "category": "GUEST"}'
```

```http
HTTP/1.1 409 
X-Request-Id: 8ee37188-1751-4358-8c70-5906b4648558
Content-Type: application/problem+json

{"detail":"Имя пользователя aibek уже занято","instance":"/api/auth/register","status":409,"title":"Conflict","requestId":"8ee37188-1751-4358-8c70-5906b4648558"}
```

### Вход читателя

```bash
curl -i -X POST $B/api/auth/login -H "Content-Type: application/json" -d '{"username": "aibek", "password": "***"}'
```

```http
HTTP/1.1 200 
X-Request-Id: 70be9ccc-d2dc-4a7b-9748-59885b67f3a2
Content-Type: application/json

{"accessToken":"eyJhbGciOiJIUzI1NiJ9…","tokenType":"Bearer","expiresIn":900,"refreshToken":"R9Htt1MF…","refreshExpiresIn":604800}
```

### Вход: неверный пароль → 401

```bash
curl -i -X POST $B/api/auth/login -H "Content-Type: application/json" -d '{"username": "aibek", "password": "***"}'
```

```http
HTTP/1.1 401 
X-Request-Id: f76e418b-0d23-4d12-9f88-fae33ff78df6
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Неверное имя пользователя или пароль","instance":"/api/auth/login","status":401,"title":"Unauthorized","requestId":"f76e418b-0d23-4d12-9f88-fae33ff78df6"}
```

### Вход: неизвестный пользователь → 401 (тот же ответ)

```bash
curl -i -X POST $B/api/auth/login -H "Content-Type: application/json" -d '{"username": "nobody", "password": "***"}'
```

```http
HTTP/1.1 401 
X-Request-Id: e1c8dd94-2f05-4431-b9d4-3461f8a4f6a1
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Неверное имя пользователя или пароль","instance":"/api/auth/login","status":401,"title":"Unauthorized","requestId":"e1c8dd94-2f05-4431-b9d4-3461f8a4f6a1"}
```

### Обновление токенов

```bash
curl -i -X POST $B/api/auth/refresh -H "Content-Type: application/json" -d '{"refreshToken":"$RT"}'
```

```http
HTTP/1.1 200 
X-Request-Id: 122ba308-2c7f-4a47-bdff-8975676b9f8b
Content-Type: application/json

{"accessToken": "eyJhbGciOiJIUzI1NiJ9…", "tokenType": "Bearer", "expiresIn": 900, "refreshToken": "nHPlHg96CMAoqEkFPm3G…", "refreshExpiresIn": 604800}
```

### Повторное использование старого refresh-токена → 401

```bash
curl -i -X POST $B/api/auth/refresh -H "Content-Type: application/json" -d '{"refreshToken":"$OLD_RT"}'
```

```http
HTTP/1.1 401 
X-Request-Id: 0bc264bf-1265-481a-a313-51aeb3683978
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Токен обновления недействителен или истёк","instance":"/api/auth/refresh","status":401,"title":"Unauthorized","requestId":"0bc264bf-1265-481a-a313-51aeb3683978"}
```

## 4. Администрирование `/api/admin/**`

### Админ создаёт библиотекаря

```bash
curl -i -X POST $B/api/admin/librarians -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" -d '{"username": "librarian1", "password": "***"}'
```

```http
HTTP/1.1 201 
X-Request-Id: c6c74627-3f4c-469e-9677-1365c87b518b
Location: /api/admin/librarians/3
Content-Type: application/json

{"id":3,"username":"librarian1","role":"LIBRARIAN","cardNumber":null}
```

### Читатель пытается создать библиотекаря → 403

```bash
curl -i -X POST $B/api/admin/librarians -H "Authorization: Bearer $READER" -H "Content-Type: application/json" -d '{"username": "hacker", "password": "***"}'
```

```http
HTTP/1.1 403 
X-Request-Id: 38396715-e4c5-47df-9324-845149df87d9
Content-Type: application/problem+json

{"detail":"Недостаточно прав для выполнения операции","instance":"/api/admin/librarians","status":403,"title":"Forbidden","requestId":"38396715-e4c5-47df-9324-845149df87d9"}
```

## 5. Текущий читатель `/api/me/**`

### GET /api/me (читатель)

```bash
curl -i -X GET $B/api/me -H "Authorization: Bearer $READER"
```

```http
HTTP/1.1 200 
X-Request-Id: 4dc510e6-e932-4be0-b82c-966c3c929de6
Content-Type: application/json

{"cardNumber":"R-00004","fullName":"Айбек Токтоматов","category":"STUDENT"}
```

### GET /api/me библиотекарем → 403

```bash
curl -i -X GET $B/api/me -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 403 
X-Request-Id: d37f494d-c62f-408a-bbc7-c87e10b170ba
Content-Type: application/problem+json

{"detail":"Недостаточно прав для выполнения операции","instance":"/api/me","status":403,"title":"Forbidden","requestId":"d37f494d-c62f-408a-bbc7-c87e10b170ba"}
```

## 6. Книги `/api/books/**`

### GET /api/books?size=2

```bash
curl -i -X GET $B/api/books?size=2
```

```http
HTTP/1.1 200 
X-Request-Id: 973d4bf1-c4d7-4502-a815-e4f22a03c554
Content-Type: application/json

{"content":[{"isbn":"9785446109149","title":"Java. Эффективное программирование","authors":["Джошуа Блох"],"year":2019,"totalCopies":2,"availableCopies":2,"version":0},{"isbn":"9785170906302","title":"Война и мир","authors":["Л. Н. Толстой"],"year":2015,"totalCopies":1,"availableCopies":1,"version":0}],"page":0,"size":2,"totalElements":4,"totalPages":2}
```

### GET /api/books?q=java

```bash
curl -i -X GET $B/api/books?q=java&size=2
```

```http
HTTP/1.1 200 
X-Request-Id: e4cfac06-a3da-43bd-affb-d80b392345f8
Content-Type: application/json

{"content":[{"isbn":"9785446109149","title":"Java. Эффективное программирование","authors":["Джошуа Блох"],"year":2019,"totalCopies":2,"availableCopies":2,"version":0},{"isbn":"9785446111012","title":"Java. Библиотека профессионала","authors":["Кей Хорстманн","Гари Корнелл"],"year":2022,"totalCopies":3,"availableCopies":3,"version":0}],"page":0,"size":2,"totalElements":2,"totalPages":1}
```

### GET /api/books/search?author=Блох

```bash
curl -i -X GET $B/api/books/search?author=%D0%91%D0%BB%D0%BE%D1%85
```

```http
HTTP/1.1 200 
X-Request-Id: 1f145382-4a5e-42a2-9865-44f528e8dc2c
Content-Type: application/json

{"content":[],"page":0,"size":10,"totalElements":0,"totalPages":0}
```

### GET /api/books/{isbn}

```bash
curl -i -X GET $B/api/books/9785446109606
```

```http
HTTP/1.1 200 
X-Request-Id: 9679680c-859c-4fc7-b3fd-2197ed26b956
Content-Type: application/json

{"isbn":"9785446109606","title":"Чистый код","authors":["Роберт Мартин"],"year":2019,"totalCopies":1,"availableCopies":1,"version":0}
```

### GET /api/books/{isbn} — нет книги → 404

```bash
curl -i -X GET $B/api/books/9780000000002
```

```http
HTTP/1.1 404 
X-Request-Id: 293c4221-86d4-47e1-99a8-ef3aab5d29c5
Content-Type: application/problem+json

{"detail":"Книга с ISBN 9780000000002 не найдена в каталоге","instance":"/api/books/9780000000002","status":404,"title":"Not Found","requestId":"293c4221-86d4-47e1-99a8-ef3aab5d29c5"}
```

### POST /api/books (библиотекарь)

```bash
curl -i -X POST $B/api/books -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"isbn": "9780134685991", "title": "Effective Java", "authors": ["Joshua Bloch"], "year": 2018, "copies": 2}'
```

```http
HTTP/1.1 201 
X-Request-Id: 1493a5ce-279d-4509-adc4-74e33753288e
Location: /api/books/9780134685991
Content-Type: application/json

{"isbn":"9780134685991","title":"Effective Java","authors":["Joshua Bloch"],"year":2018,"totalCopies":2,"availableCopies":2,"version":0}
```

### POST /api/books — ошибки валидации → 400

```bash
curl -i -X POST $B/api/books -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"isbn": "123", "title": "", "authors": [], "year": 3000, "copies": -1}'
```

```http
HTTP/1.1 400 
X-Request-Id: ae272c8f-8a14-45c1-b885-49c09c38bb5e
Content-Type: application/problem+json

{"detail":"Переданные данные не прошли проверку","instance":"/api/books","status":400,"title":"Bad Request","errors":[{"field":"authors","message":"Список авторов не может быть пустым"},{"field":"title","message":"Название книги обязательно"},{"field":"copies","message":"Количество экземпляров должно быть не меньше 1"}],"requestId":"ae272c8f-8a14-45c1-b885-49c09c38bb5e"}
```

### PUT /api/books/{isbn}

```bash
curl -i -X PUT $B/api/books/9780134685991 -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"title": "Effective Java, 3rd ed.", "year": 2018, "copies": 3, "version": 0}'
```

```http
HTTP/1.1 200 
X-Request-Id: 2bcfb35e-60a5-4676-b7b0-da587b63da88
Content-Type: application/json

{"isbn":"9780134685991","title":"Effective Java, 3rd ed.","authors":["Joshua Bloch"],"year":2018,"totalCopies":3,"availableCopies":3,"version":1}
```

### PUT /api/books/{isbn} — устаревшая версия → 409

```bash
curl -i -X PUT $B/api/books/9780134685991 -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"title": "Старое", "year": 2018, "copies": 3, "version": 0}'
```

```http
HTTP/1.1 409 
X-Request-Id: ce709e1b-e8d4-40a9-9110-4e14db13e834
Content-Type: application/problem+json

{"detail":"Данные были изменены другим пользователем: версия устарела. Получите актуальные данные и повторите попытку.","instance":"/api/books/9780134685991","status":409,"title":"Conflict","requestId":"ce709e1b-e8d4-40a9-9110-4e14db13e834"}
```

### Читатель создаёт книгу → 403

```bash
curl -i -X POST $B/api/books -H "Authorization: Bearer $READER" -H "Content-Type: application/json" -d '{"isbn": "9780134685991", "title": "X", "authors": ["Y"], "year": 2018, "copies": 1}'
```

```http
HTTP/1.1 403 
X-Request-Id: dffbb364-f012-48f5-9a62-d468edd568b3
Content-Type: application/problem+json

{"detail":"Недостаточно прав для выполнения операции","instance":"/api/books","status":403,"title":"Forbidden","requestId":"dffbb364-f012-48f5-9a62-d468edd568b3"}
```

## 7. Читатели `/api/readers/**`

### GET /api/readers

```bash
curl -i -X GET $B/api/readers?size=2 -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: 3a96144c-45bc-41eb-805b-cf65e8967406
Content-Type: application/json

[{"cardNumber":"R-00001","fullName":"Нуртилек Калыгулов","category":"STUDENT"},{"cardNumber":"R-00002","fullName":"Алексей Смирнов","category":"GUEST"},{"cardNumber":"R-00003","fullName":"Иван Петров","category":"TEACHER"},{"cardNumber":"R-00004","fullName":"Айбек Токтоматов","category":"STUDENT"}]
```

### GET /api/readers/{cardNumber}

```bash
curl -i -X GET $B/api/readers/R-00002 -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: 044dc582-5b05-425b-9427-2022002bc4ad
Content-Type: application/json

{"cardNumber":"R-00002","fullName":"Алексей Смирнов","category":"GUEST"}
```

### POST /api/readers

```bash
curl -i -X POST $B/api/readers -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"cardNumber": "R-00100", "fullName": "Мээрим Асанова", "category": "TEACHER"}'
```

```http
HTTP/1.1 201 
X-Request-Id: b97f159d-64af-4402-99d9-598157f50a0b
Location: /api/readers/R-00100
Content-Type: application/json

{"cardNumber":"R-00100","fullName":"Мээрим Асанова","category":"TEACHER"}
```

### POST /api/readers — номер занят → 409

```bash
curl -i -X POST $B/api/readers -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"cardNumber": "R-00100", "fullName": "Дубль", "category": "GUEST"}'
```

```http
HTTP/1.1 409 
X-Request-Id: b34712e5-b551-4d4c-8b15-f32dcdb07236
Content-Type: application/problem+json

{"detail":"Читатель с номером билета R-00100 уже зарегистрирован","instance":"/api/readers","status":409,"title":"Conflict","requestId":"b34712e5-b551-4d4c-8b15-f32dcdb07236"}
```

## 8. Выдачи `/api/loans/**`

### POST /api/loans

```bash
curl -i -X POST $B/api/loans -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"cardNumber": "R-00003", "isbn": "9785446111012"}'
```

```http
HTTP/1.1 201 
X-Request-Id: 7bec1b96-8e02-427a-a2a1-81e9ad469ff4
Location: /api/loans/1
Content-Type: application/json

{"id":1,"isbn":"9785446111012","cardNumber":"R-00003","issuedOn":"2026-12-07","dueOn":"2027-01-06","returnedOn":null,"overdue":false}
```

### POST /api/loans — лимит GUEST (1 книга) → 409

Перед этим R-00002 (GUEST) уже получил одну книгу.

```bash
curl -i -X POST $B/api/loans -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"cardNumber": "R-00002", "isbn": "9785446111012"}'
```

```http
HTTP/1.1 409 
X-Request-Id: 1a31d93c-422d-475e-95b4-020930f9b5aa
Content-Type: application/problem+json

{"detail":"Превышен лимит книг на руках (1) для читателя R-00002","instance":"/api/loans","status":409,"title":"Conflict","requestId":"1a31d93c-422d-475e-95b4-020930f9b5aa"}
```

### POST /api/loans — нет экземпляров → 409

Единственный экземпляр «Войны и мира» уже выдан.

```bash
curl -i -X POST $B/api/loans -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"cardNumber": "R-00100", "isbn": "9785170906302"}'
```

```http
HTTP/1.1 409 
X-Request-Id: 4d63469a-fe28-4ff5-b363-2a6b5e02521f
Content-Type: application/problem+json

{"detail":"Нет свободных экземпляров книги Война и мир ","instance":"/api/loans","status":409,"title":"Conflict","requestId":"4d63469a-fe28-4ff5-b363-2a6b5e02521f"}
```

### POST /api/loans/batch

```bash
curl -i -X POST $B/api/loans/batch -H "Authorization: Bearer $LIB" -H "Content-Type: application/json" -d '{"cardNumber": "R-00100", "isbns": ["9785446109606", "9780134685991"]}'
```

```http
HTTP/1.1 201 
X-Request-Id: 58c7f3fe-68bc-42c8-80a7-32857ea7552a
Location: /api/loans/batch
Content-Type: application/json

[{"id":4,"isbn":"9785446109606","cardNumber":"R-00100","issuedOn":"2026-12-07","dueOn":"2027-01-06","returnedOn":null,"overdue":false},{"id":5,"isbn":"9780134685991","cardNumber":"R-00100","issuedOn":"2026-12-07","dueOn":"2027-01-06","returnedOn":null,"overdue":false}]
```

### GET /api/loans?size=2

```bash
curl -i -X GET $B/api/loans?size=2 -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: 4cacd4a0-e09f-4f9f-926f-f7fb43b21cd5
Content-Type: application/json

{"content":[{"id":2,"isbn":"9785446109149","cardNumber":"R-00002","issuedOn":"2026-12-07","dueOn":"2026-12-14","returnedOn":null,"overdue":false},{"id":1,"isbn":"9785446111012","cardNumber":"R-00003","issuedOn":"2026-12-07","dueOn":"2027-01-06","returnedOn":null,"overdue":false}],"page":0,"size":2,"totalElements":5,"totalPages":3}
```

### GET /api/loans/{id}

```bash
curl -i -X GET $B/api/loans/1 -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: 8420512a-33f9-424a-b96b-0b319bf2a42f
Content-Type: application/json

{"id":1,"isbn":"9785446111012","cardNumber":"R-00003","issuedOn":"2026-12-07","dueOn":"2027-01-06","returnedOn":null,"overdue":false}
```

### POST /api/loans/{id}/return

```bash
curl -i -X POST $B/api/loans/1/return -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: 9ca24625-7a36-499e-bd8e-d3aad2854e1a
Content-Type: application/json

{"id":1,"isbn":"9785446111012","cardNumber":"R-00003","issuedOn":"2026-12-07","dueOn":"2027-01-06","returnedOn":"2026-12-07","overdue":false}
```

### POST /api/loans/{id}/return — нет выдачи → 404

```bash
curl -i -X POST $B/api/loans/99999/return -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 404 
X-Request-Id: 56809dfe-5ded-4009-907b-a52d81ffe3f8
Content-Type: application/problem+json

{"detail":"Выдача с номером 99999 не найдена","instance":"/api/loans/99999/return","status":404,"title":"Not Found","requestId":"56809dfe-5ded-4009-907b-a52d81ffe3f8"}
```

### GET /api/me/loans (читатель)

```bash
curl -i -X GET $B/api/me/loans -H "Authorization: Bearer $READER"
```

```http
HTTP/1.1 200 
X-Request-Id: be95dfff-7ff6-4b9b-ac20-1e85ec1675a0
Content-Type: application/json

[{"id":6,"isbn":"9785446111012","cardNumber":"R-00004","issuedOn":"2026-12-07","dueOn":"2026-12-21","returnedOn":null,"overdue":false}]
```

### GET /api/loans/{id} — своя выдача (читатель)

```bash
curl -i -X GET $B/api/loans/6 -H "Authorization: Bearer $READER"
```

```http
HTTP/1.1 200 
X-Request-Id: f341b9d1-3ea2-4c33-9b0f-3585965db477
Content-Type: application/json

{"id":6,"isbn":"9785446111012","cardNumber":"R-00004","issuedOn":"2026-12-07","dueOn":"2026-12-21","returnedOn":null,"overdue":false}
```

### GET /api/loans/{id} — чужая выдача → 403

```bash
curl -i -X GET $B/api/loans/1 -H "Authorization: Bearer $READER"
```

```http
HTTP/1.1 403 
X-Request-Id: b6d19dbf-a951-40e7-89ba-516c7342f304
Content-Type: application/problem+json

{"detail":"Недостаточно прав для выполнения операции","instance":"/api/loans/1","status":403,"title":"Forbidden","requestId":"b6d19dbf-a951-40e7-89ba-516c7342f304"}
```

### GET /api/readers/{cardNumber}/loans

```bash
curl -i -X GET $B/api/readers/R-00100/loans -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: 0355b1e6-bd63-4ac8-a300-88ca3628ab6c
Content-Type: application/json

[{"id":4,"isbn":"9785446109606","cardNumber":"R-00100","issuedOn":"2026-12-07","dueOn":"2027-01-06","returnedOn":null,"overdue":false},{"id":5,"isbn":"9780134685991","cardNumber":"R-00100","issuedOn":"2026-12-07","dueOn":"2027-01-06","returnedOn":null,"overdue":false}]
```

## 9. Отчёты `/api/reports/**`

### GET /api/reports/top?n=3

```bash
curl -i -X GET $B/api/reports/top?n=3 -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: 4c39b0b6-ff36-4b02-9812-a0c654e28824
Content-Type: application/json

[{"title":"Java. Библиотека профессионала","loans":2},{"title":"Effective Java, 3rd ed.","loans":1},{"title":"Java. Эффективное программирование","loans":1}]
```

### GET /api/reports/by-category

```bash
curl -i -X GET $B/api/reports/by-category -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: cc84fd03-c3c4-4fca-95cd-2545cc990252
Content-Type: application/json

{"GUEST":1,"STUDENT":1,"TEACHER":4}
```

### GET /api/reports/authors

```bash
curl -i -X GET $B/api/reports/authors -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: afcd5574-ba39-46bf-95fc-5e361b00afff
Content-Type: application/json

["Joshua Bloch","Гари Корнелл","Джошуа Блох","Кей Хорстманн","Л. Н. Толстой","Роберт Мартин"]
```

## 10. Персоны `/api/persons/**` (доп. фича ЛР 5, только ADMIN)

### POST /api/persons

```bash
curl -i -X POST $B/api/persons -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" -d '{"name": "Асель", "age": 30, "inn": 12345678901234}'
```

```http
HTTP/1.1 201 
X-Request-Id: 815d8deb-301a-467f-9a18-6ce523fb4658
Location: /api/persons/3
Content-Type: application/json

{"id":3,"name":"Асель","age":30,"inn":12345678901234}
```

### POST /api/persons — ИНН занят → 409

```bash
curl -i -X POST $B/api/persons -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" -d '{"name": "Дубль", "age": 31, "inn": 12345678901234}'
```

```http
HTTP/1.1 409 
X-Request-Id: c9d2d05a-4b6f-418b-83df-8d17974533e7
Content-Type: application/problem+json

{"detail":"Персона с ИНН 12345678901234 уже зарегистрирована","instance":"/api/persons","status":409,"title":"Conflict","requestId":"c9d2d05a-4b6f-418b-83df-8d17974533e7"}
```

### GET /api/persons

```bash
curl -i -X GET $B/api/persons -H "Authorization: Bearer $ADMIN"
```

```http
HTTP/1.1 200 
X-Request-Id: dd04ae65-e38e-47a6-a10c-a909ea06165b
Content-Type: application/json

{"content":[{"id":1,"name":"Atambek","age":19,"inn":22406200801061},{"id":2,"name":"Alina","age":21,"inn":12005200600845},{"id":3,"name":"Асель","age":30,"inn":12345678901234}],"page":0,"size":10,"totalElements":3,"totalPages":1}
```

### GET /api/persons/{id}

```bash
curl -i -X GET $B/api/persons/3 -H "Authorization: Bearer $ADMIN"
```

```http
HTTP/1.1 200 
X-Request-Id: 805e1ca2-b439-4652-bd9f-cbb17b58023d
Content-Type: application/json

{"id":3,"name":"Асель","age":30,"inn":12345678901234}
```

### PUT /api/persons/{id}

```bash
curl -i -X PUT $B/api/persons/3 -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" -d '{"name": "Асель К.", "age": 31}'
```

```http
HTTP/1.1 200 
X-Request-Id: b04a11b9-5c58-4325-8972-2b40616ddcb2
Content-Type: application/json

{"id":3,"name":"Асель К.","age":31,"inn":12345678901234}
```

### DELETE /api/persons/{id}

```bash
curl -i -X DELETE $B/api/persons/3 -H "Authorization: Bearer $ADMIN"
```

```http
HTTP/1.1 204 
X-Request-Id: 4ab8fb16-fdc6-4060-bf0a-5d413939b02c

```

### GET /api/persons/{id} — нет → 404

```bash
curl -i -X GET $B/api/persons/3 -H "Authorization: Bearer $ADMIN"
```

```http
HTTP/1.1 404 
X-Request-Id: f253dc1a-1d33-4399-9ffd-16bae9256dda
Content-Type: application/problem+json

{"detail":"Персона с id 3 не найдена","instance":"/api/persons/3","status":404,"title":"Not Found","requestId":"f253dc1a-1d33-4399-9ffd-16bae9256dda"}
```

### Persons библиотекарем → 403

```bash
curl -i -X GET $B/api/persons -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 403 
X-Request-Id: 45f69916-d5a0-4e89-879c-0d8fa85cc54c
Content-Type: application/problem+json

{"detail":"Недостаточно прав для выполнения операции","instance":"/api/persons","status":403,"title":"Forbidden","requestId":"45f69916-d5a0-4e89-879c-0d8fa85cc54c"}
```

## 11. Ошибки 401 и 403

### GET /api/me без токена → 401

```bash
curl -i -X GET $B/api/me
```

```http
HTTP/1.1 401 
X-Request-Id: c5773aa9-0e3e-48a4-bdb9-3f3c7c93ee75
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Требуется аутентификация: токен отсутствует, недействителен или истёк","instance":"/api/me","status":401,"title":"Unauthorized","requestId":"c5773aa9-0e3e-48a4-bdb9-3f3c7c93ee75"}
```

### GET /api/me с испорченной подписью → 401

```bash
curl -i -X GET $B/api/me -H "Authorization: Bearer $BROKEN"
```

```http
HTTP/1.1 401 
X-Request-Id: 467e144f-a497-4181-96c5-9c6a8f94fa43
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Требуется аутентификация: токен отсутствует, недействителен или истёк","instance":"/api/me","status":401,"title":"Unauthorized","requestId":"467e144f-a497-4181-96c5-9c6a8f94fa43"}
```

## 12. ЛР 7: сведения Open Library

### GET /api/books/{isbn}/details

```bash
curl -i -X GET $B/api/books/9780134685991/details
```

```http
HTTP/1.1 200 
X-Request-Id: a855f2fe-e200-4cce-b3a6-45d370913cd9
Content-Type: application/json

{"publisher":"Addison-Wesley Professional","pages":416,"publishDate":"December 27, 2017","coverUrl":"https://covers.openlibrary.org/b/id/12420356-L.jpg"}
```

### GET /api/books/{isbn}/details — повтор (из кэша)

Второй запрос не уходит наружу: в журнале нет второй строки «Запрос к Open Library», Timer library.openlibrary.requests не растёт.

```bash
curl -i -X GET $B/api/books/9780134685991/details
```

```http
HTTP/1.1 200 
X-Request-Id: 2116a0a7-be59-434c-ad6b-77f44d4b9072
Content-Type: application/json

{"publisher":"Addison-Wesley Professional","pages":416,"publishDate":"December 27, 2017","coverUrl":"https://covers.openlibrary.org/b/id/12420356-L.jpg"}
```

### GET /api/books/{isbn}/details — книги нет в каталоге → 404

```bash
curl -i -X GET $B/api/books/9780000000002/details
```

```http
HTTP/1.1 404 
X-Request-Id: 8b1e1f4d-08ab-4dda-a3fa-f2a2ade6fcbc
Content-Type: application/problem+json

{"detail":"Книга с ISBN 9780000000002 не найдена в каталоге","instance":"/api/books/9780000000002/details","status":404,"title":"Not Found","requestId":"8b1e1f4d-08ab-4dda-a3fa-f2a2ade6fcbc"}
```

### POST /api/books/details/batch

```bash
curl -i -X POST $B/api/books/details/batch -H "Content-Type: application/json" -d '{"isbns": ["9780134685991", "9785446109606", "bad-isbn"]}'
```

```http
HTTP/1.1 200 
X-Request-Id: 276680f2-13a9-451c-b583-a19a53221cd3
Content-Type: application/json

[{"isbn":"9780134685991","details":{"publisher":"Addison-Wesley Professional","pages":416,"publishDate":"December 27, 2017","coverUrl":"https://covers.openlibrary.org/b/id/12420356-L.jpg"},"error":null},{"isbn":"9785446109606","details":null,"error":"Open Library не знает книгу с ISBN 9785446109606"},{"isbn":"bad-isbn","details":null,"error":"Некорректный ISBN: badisbn"}]
```

## 13. ЛР 7: обложки и импорт CSV

### PUT /api/books/{isbn}/cover (библиотекарь, PNG 400×300)

```bash
curl -i -X PUT $B/api/books/9785446109606/cover -H "Authorization: Bearer $LIB" -F file=@cover.png
```

```http
HTTP/1.1 204 
X-Request-Id: df805a6e-f322-4110-a2b4-eb8dff96a58c

```

### GET /api/books/{isbn}/cover

```bash
curl -i -X GET $B/api/books/9785446109606/cover
```

```http
HTTP/1.1 200 
X-Request-Id: afe53b36-ca21-47f2-979b-77a6b4220fdf
Content-Type: image/png

<165016 байт двоичных данных>
```

### GET /api/books/{isbn}/cover?size=small

```bash
curl -i -X GET $B/api/books/9785446109606/cover?size=small
```

```http
HTTP/1.1 200 
X-Request-Id: e49978b4-3b65-4e38-bf78-5415932e4b8e
Content-Type: image/png

<26437 байт двоичных данных>
```

### PUT …/cover — текст под видом PNG → 415

```bash
curl -i -X PUT $B/api/books/9785446109606/cover -H "Authorization: Bearer $LIB" -F "file=@fake.png;type=image/png"
```

```http
HTTP/1.1 415 
X-Request-Id: 180f56d6-77e6-494c-b2a7-a3ca27b44a56
Content-Type: application/problem+json

{"detail":"Допускаются только изображения PNG и JPEG (тип определяется по содержимому файла)","instance":"/api/books/9785446109606/cover","status":415,"title":"Unsupported Media Type","requestId":"180f56d6-77e6-494c-b2a7-a3ca27b44a56"}
```

### PUT …/cover — файл 3 МБ → 413

```bash
curl -i -X PUT $B/api/books/9785446109606/cover -H "Authorization: Bearer $LIB" -F "file=@big.png;type=image/png"
```

```http
HTTP/1.1 413 
X-Request-Id: 0ad56fc2-daa7-4dce-b98b-646ab37557a9
Content-Type: application/problem+json

{"detail":"Файл слишком большой: допускается не более 2 МБ","instance":"/api/books/9785446109606/cover","status":413,"title":"Content Too Large","requestId":"0ad56fc2-daa7-4dce-b98b-646ab37557a9"}
```

### PUT …/cover — читатель → 403

```bash
curl -i -X PUT $B/api/books/9785446109606/cover -H "Authorization: Bearer $READER" -F file=@cover.png
```

```http
HTTP/1.1 403 
X-Request-Id: b5ad78ac-13ea-45b1-84e9-3569c5ccdd8d
Content-Type: application/problem+json

{"detail":"Недостаточно прав для выполнения операции","instance":"/api/books/9785446109606/cover","status":403,"title":"Forbidden","requestId":"b5ad78ac-13ea-45b1-84e9-3569c5ccdd8d"}
```

### DELETE …/cover — без токена → 401

```bash
curl -i -X DELETE $B/api/books/9785446109606/cover
```

```http
HTTP/1.1 401 
X-Request-Id: b36f09e0-48f0-40ca-8297-9eb466c508ac
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Требуется аутентификация: токен отсутствует, недействителен или истёк","instance":"/api/books/9785446109606/cover","status":401,"title":"Unauthorized","requestId":"b36f09e0-48f0-40ca-8297-9eb466c508ac"}
```

### DELETE …/cover (библиотекарь)

```bash
curl -i -X DELETE $B/api/books/9785446109606/cover -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 204 
X-Request-Id: aa3d1d9a-127a-4b74-85be-f564f8db7d03

```

### GET …/cover — обложки нет → 404

```bash
curl -i -X GET $B/api/books/9785446109606/cover
```

```http
HTTP/1.1 404 
X-Request-Id: 0f26d218-eb3f-47df-8158-ece9af0399b8
Content-Type: application/problem+json

{"detail":"У книги с ISBN 9785446109606 нет обложки","instance":"/api/books/9785446109606/cover","status":404,"title":"Not Found","requestId":"0f26d218-eb3f-47df-8158-ece9af0399b8"}
```

### POST /api/books/import (CSV формата ЛР 2)

```bash
curl -i -X POST $B/api/books/import -H "Authorization: Bearer $LIB" -F file=@books.csv
```

```http
HTTP/1.1 200 
X-Request-Id: cd5909cf-abc7-4f8e-91ab-590ac9aa86ca
Content-Type: application/json

{"added":1,"errors":["Строка 3: Некорректный ISBN: bad"]}
```

### DELETE /api/books/{isbn}

```bash
curl -i -X DELETE $B/api/books/9780132350884 -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 204 
X-Request-Id: 1944f01f-b1b9-4e3e-a60f-0c58894af7bf

```

## 14. ЛР 7: просмотры и файлы отчётов

### GET /api/reports/views

```bash
curl -i -X GET $B/api/reports/views -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: 06c4e344-aad4-4034-b4a3-ffda29eb40b5
Content-Type: application/json

{"9785446109606":1}
```

### GET /api/reports/files

```bash
curl -i -X GET $B/api/reports/files -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: fbd7a4ed-6865-4a1b-8c54-cd743d1ada20
Content-Type: application/json

["overdue-2026-12-07.csv"]
```

### GET /api/reports/files/{name}

```bash
curl -i -X GET $B/api/reports/files/overdue-2026-12-07.csv -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 200 
X-Request-Id: b61d743c-309d-4734-a792-be7c3b469797
Content-Disposition: attachment; filename="overdue-2026-12-07.csv"; filename*=UTF-8''overdue-2026-12-07.csv
Content-Type: text/csv;charset=UTF-8

cardNumber;fullName;title;dueOn;daysOverdue

```

### GET /api/reports/files/{name} — обход каталогов → 400

```bash
curl -i -X GET $B/api/reports/files/..%2F..%2Fpom.xml -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 400 
Content-Type: text/html;charset=utf-8

<!doctype html><html lang="en"><head><title>HTTP Status 400 – Bad Request</title><style type="text/css">body {font-family:Tahoma,Arial,sans-serif;} h1, h2, h3, b {color:white;background-color:#525D76;} h1 {font-size:22px;} h2 {font-size:16px;} h3 {font-size:14px;} p {font-size:12px;} a {color:black;} .line {height:1px;background-color:#525D76;border:none;}</style></head><body><h1>HTTP Status 400 – Bad Request</h1></body></html>
```

### GET /api/reports/files/{name} — нет файла → 404

```bash
curl -i -X GET $B/api/reports/files/overdue-1999-01-01.csv -H "Authorization: Bearer $LIB"
```

```http
HTTP/1.1 404 
X-Request-Id: 104ca30c-9f23-4757-b151-57d874c0572d
Content-Type: application/problem+json

{"detail":"Файл отчёта overdue-1999-01-01.csv не найден","instance":"/api/reports/files/overdue-1999-01-01.csv","status":404,"title":"Not Found","requestId":"104ca30c-9f23-4757-b151-57d874c0572d"}
```

### GET /api/reports/files — без токена → 401

```bash
curl -i -X GET $B/api/reports/files
```

```http
HTTP/1.1 401 
X-Request-Id: 6ac8ad5d-86d0-4c30-bdf9-c29e762c5865
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Требуется аутентификация: токен отсутствует, недействителен или истёк","instance":"/api/reports/files","status":401,"title":"Unauthorized","requestId":"6ac8ad5d-86d0-4c30-bdf9-c29e762c5865"}
```

## 15. ЛР 9: идентификатор запроса `X-Request-Id`

### Без заголовка — новый UUID в ответе

```bash
curl -i -X GET $B/api/books?size=1
```

```http
HTTP/1.1 200 
X-Request-Id: b175cb1d-7e35-4d64-a8d0-745230451abe
Content-Type: application/json

{"content":[{"isbn":"9785446109149","title":"Java. Эффективное программирование","authors":["Джошуа Блох"],"year":2019,"totalCopies":2,"availableCopies":1,"version":0}],"page":0,"size":1,"totalElements":5,"totalPages":5}
```

### Свой идентификатор возвращается и попадает в ProblemDetail

```bash
curl -i -X GET $B/api/books/9780000000002 -H "X-Request-Id: demo-lab9-001"
```

```http
HTTP/1.1 404 
X-Request-Id: demo-lab9-001
Content-Type: application/problem+json

{"detail":"Книга с ISBN 9780000000002 не найдена в каталоге","instance":"/api/books/9780000000002","status":404,"title":"Not Found","requestId":"demo-lab9-001"}
```

### Небезопасный идентификатор (пробел, > 64 символов) заменяется

```bash
curl -i -X GET $B/api/books?size=1 -H "X-Request-Id: bad id xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
```

```http
HTTP/1.1 200 
X-Request-Id: 955bedc5-9471-4776-8e59-e240c0d9a78b
Content-Type: application/json

{"content":[{"isbn":"9785446109149","title":"Java. Эффективное программирование","authors":["Джошуа Блох"],"year":2019,"totalCopies":2,"availableCopies":1,"version":0}],"page":0,"size":1,"totalElement …(сокращено)
```

### requestId в отказе Spring Security (401)

```bash
curl -i -X GET $B/api/readers -H "X-Request-Id: demo-lab9-401"
```

```http
HTTP/1.1 401 
X-Request-Id: demo-lab9-401
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Требуется аутентификация: токен отсутствует, недействителен или истёк","instance":"/api/readers","status":401,"title":"Unauthorized","requestId":"demo-lab9-401"}
```

## 16. ЛР 9: Actuator (порт управления 9091)

В профиле prod Actuator слушает отдельный порт 9091, который Compose не публикует на хост (решение пользователя). Поэтому запросы выполняются изнутри контейнера `app` (BusyBox `wget`, `-S` печатает заголовки ответа). Токен администратора берётся с основного порта, как в разделе 1. BusyBox `wget` при кодах 4xx не печатает тело ответа (строка `# wget: server returned error`);
тело отказа — тот же ProblemDetail, что в разделе 11 (проверено тестами
`OperationsIntegrationTest.actuatorDenied_isProblemDetail_notLoginRedirect` и
`ManagementPortIntegrationTest.securityRulesApplyOnManagementPort`).

### GET /actuator/health — без токена (только статус)

```bash
docker compose exec -T app wget -S -q -O - http://localhost:9091/actuator/health
```

```http
HTTP/1.1 200
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"groups":["liveness","readiness"],"status":"UP"}
```

### GET /actuator/health — ADMIN (все составляющие)

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/health
```

```http
HTTP/1.1 200
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"components":{"db":{"details":{"database":"PostgreSQL","validationQuery":"isValid()"},"status":"UP"},"diskSpace":{"details":{"total":626887958528,"free":345909403648,"threshold":10485760,"path":"/app/.","exists":true},"status":"UP"},"livenessState":{"status":"UP"},"openLibrary":{"details":{"status":200,"responseTimeMs":263},"status":"UP"},"ping":{"status":"UP"},"readinessState":{"status":"UP"},"ssl":{"details":{"expiringChains":[],"invalidChains":[],"validChains":[]},"status":"UP"}},"groups":["liveness","readiness"],"status":"UP"}
```

### GET /actuator/health/liveness

```bash
docker compose exec -T app wget -S -q -O - http://localhost:9091/actuator/health/liveness
```

```http
HTTP/1.1 200
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"status":"UP"}
```

### GET /actuator/health/readiness — ADMIN (db + readinessState, без openLibrary)

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/health/readiness
```

```http
HTTP/1.1 200
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"components":{"db":{"details":{"database":"PostgreSQL","validationQuery":"isValid()"},"status":"UP"},"readinessState":{"status":"UP"}},"status":"UP"}
```

### GET /actuator/info — ADMIN

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/info
```

```http
HTTP/1.1 200
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"build":{"artifact":"library","name":"library","time":"2026-12-07T10:26:03.654Z","version":"1.0-SNAPSHOT","group":"kg.course"}}
```

### GET /actuator/info — без токена → 401

```bash
docker compose exec -T app wget -S -q -O - http://localhost:9091/actuator/info
```

```http
HTTP/1.1 401
# wget: server returned error: HTTP/1.1 401

```

### GET /actuator/metrics — библиотекарь → 403

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $LIB" http://localhost:9091/actuator/metrics
```

```http
HTTP/1.1 403
# wget: server returned error: HTTP/1.1 403

```

### GET /actuator/metrics — ADMIN (список, сокращён)

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/metrics
```

```http
HTTP/1.1 200
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"names":["application.ready.time","application.started.time","cache.size","disk.free","disk.total","executor.active","executor.completed","executor.pool.core","executor.pool.max","executor.pool.size","executor.queue.remaining","executor.queued","hikaricp.connections","hikaricp.connections.acquire","hikaricp.connections.active","hikaricp.connections.creation","hikaricp.connections.idle","hikaricp.connections.max","hikaricp.connections.min","hikaricp.connections.pending","hikaricp.connections.timeout","hikaricp.connections.usage","http.server.requests","http.server.requests.active","jdbc.connections.active","jdbc.connections.idle","jdbc.connections.max","jdbc.connections.min","jvm.buffer.coun …(сокращено)
```

### GET /actuator/metrics/library.loans.issued

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/metrics/library.loans.issued
```

```http
HTTP/1.1 200
Content-Disposition: inline;filename=f.txt
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"availableTags":[{"tag":"category","values":["GUEST","STUDENT","TEACHER"]}],"description":"Количество выданных книг","measurements":[{"statistic":"COUNT","value":6.0}],"name":"library.loans.issued"}
```

### GET /actuator/metrics/library.loans.rejected

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/metrics/library.loans.rejected
```

```http
HTTP/1.1 200
Content-Disposition: inline;filename=f.txt
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"availableTags":[{"tag":"reason","values":["limit","overdue","no_copies"]}],"description":"Количество отказов в выдаче","measurements":[{"statistic":"COUNT","value":2.0}],"name":"library.loans.rejected"}
```

### GET /actuator/metrics/library.loans.active

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/metrics/library.loans.active
```

```http
HTTP/1.1 200
Content-Disposition: inline;filename=f.txt
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"availableTags":[],"description":"Текущее количество активных выдач","measurements":[{"statistic":"VALUE","value":5.0}],"name":"library.loans.active"}
```

### GET /actuator/metrics/library.openlibrary.requests

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/metrics/library.openlibrary.requests
```

```http
HTTP/1.1 200
Content-Disposition: inline;filename=f.txt
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"availableTags":[{"tag":"outcome","values":["not_found","success"]}],"baseUnit":"seconds","description":"Время обращения к Open Library","measurements":[{"statistic":"COUNT","value":2.0},{"statistic":"TOTAL_TIME","value":2.048190223},{"statistic":"MAX","value":1.631914918}],"name":"library.openlibrary.requests"}
```

### GET /actuator/metrics/library.loans.issued?tag=category:TEACHER

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/metrics/library.loans.issued?tag=category:TEACHER
```

```http
HTTP/1.1 200
Content-Disposition: inline;filename=f.txt
Content-Type: application/vnd.spring-boot.actuator.v3+json

{"availableTags":[],"description":"Количество выданных книг","measurements":[{"statistic":"COUNT","value":4.0}],"name":"library.loans.issued"}
```

### GET /actuator/env — не открыт → 404

```bash
docker compose exec -T app wget -S -q -O - --header "Authorization: Bearer $ADMIN" http://localhost:9091/actuator/env
```

```http
HTTP/1.1 404
# wget: server returned error: HTTP/1.1 404

```

### GET /actuator/prometheus — без токена (только порт управления), строки library_*

```bash
docker compose exec -T app wget -S -q -O - http://localhost:9091/actuator/prometheus
```

```http
HTTP/1.1 200
Content-Type: text/plain;version=0.0.4;charset=utf-8

# HELP library_loans_active Текущее количество активных выдач
# TYPE library_loans_active gauge
library_loans_active 5.0
# HELP library_loans_issued_total Количество выданных книг
# TYPE library_loans_issued_total counter
library_loans_issued_total{category="GUEST"} 1.0
library_loans_issued_total{category="STUDENT"} 1.0
library_loans_issued_total{category="TEACHER"} 4.0
# HELP library_loans_rejected_total Количество отказов в выдаче
# TYPE library_loans_rejected_total counter
library_loans_rejected_total{reason="limit"} 1.0
library_loans_rejected_total{reason="no_copies"} 1.0
library_loans_rejected_total{reason="overdue"} 0.0
# HELP library_openlibrary_requests_seconds Время обращения к Open Library
# TYPE library_openlibrary_requests_seconds summary
library_openlibrary_requests_seconds_count{outcome="not_found"} 1
library_openlibrary_requests_seconds_sum{outcome="not_found"} 0.416275305
library_openlibrary_requests_seconds_count{outcome="success"} 1
library_openlibrary_requests_seconds_sum{outcome="success"} 1.631914918
# HELP library_openlibrary_requests_seconds_max Время обращения к Open Library
# TYPE library_openlibrary_requests_seconds_max gauge
library_openlibrary_requests_seconds_max{outcome="not_found"} 0.416275305
library_openlibrary_requests_seconds_max{outcome="success"} 1.631914918
```

### GET /actuator/health на основном порту → 404

На порту приложения Actuator в prod нет: health открыт всем, поэтому отвечает обработчик «нет ресурса».

```bash
curl -i -X GET $B/actuator/health
```

```http
HTTP/1.1 404 
X-Request-Id: d05a374f-f1d6-4eb4-8d1d-dc05597057f9
Content-Type: application/problem+json

{"detail":"No static resource actuator/health.","instance":"/actuator/health","status":404,"title":"Not Found"}
```

### GET /actuator/prometheus на основном порту → 401

Правило «без токена» действует только на сервере управления — здесь требуется ADMIN.

```bash
curl -i -X GET $B/actuator/prometheus
```

```http
HTTP/1.1 401 
X-Request-Id: b521ee5a-2c4d-42cb-9cc3-d7df63da5630
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Требуется аутентификация: токен отсутствует, недействителен или истёк","instance":"/actuator/prometheus","status":401,"title":"Unauthorized","requestId":"b521ee5a-2c4d-42cb-9cc3-d7df63da5630"}
```

## 17. ЛР 9: журнал запросов (JSON ECS в prod)

Каждый запрос — одна строка журнала (логгер `kg.course.library.access`): метод, путь, код,
длительность, `requestId`, пользователь. В prod (`logging.structured.format.console=ecs`) строка —
JSON; `requestId` (MDC) и пары ключ-значение (`http.method`, `url.path`, `http.status`,
`duration.ms`, `user.name`) — отдельные поля. Реальная строка запроса из раздела 15
(`docker compose logs app`, отформатировано `python3 -m json.tool`):

```json
{
    "@timestamp": "2026-12-07T10:27:59.551797606Z",
    "log": {
        "level": "INFO",
        "logger": "kg.course.library.access"
    },
    "process": {
        "pid": 1,
        "thread": {
            "name": "http-nio-8080-exec-3"
        }
    },
    "service": {
        "name": "library",
        "version": "1.0-SNAPSHOT",
        "node": {}
    },
    "message": "GET /api/books/9780000000002 404 5 ms requestId=demo-lab9-001 user=-",
    "requestId": "demo-lab9-001",
    "http": {
        "method": "GET",
        "status": 404
    },
    "url": {
        "path": "/api/books/9780000000002"
    },
    "duration": {
        "ms": 5
    },
    "user": {
        "name": "-"
    },
    "ecs": {
        "version": "8.11"
    }
}
```

В dev та же строка — обычный текст, `requestId` в квадратных скобках перед именем логгера (шаблон
`logging.pattern.correlation`). Реальная строка из прогона `OperationsIntegrationTest` (профиль dev):

```
2026-12-07T16:24:34.380+06:00  INFO 458707 --- [library] [           main] [rid-log-1] kg.course.library.access                 : GET /api/readers 200 11 ms requestId=rid-log-1 user=ops-librarian
```
В журнал **не пишутся** строка запроса (`?…`), тело, заголовки (`Authorization`), значения
параметров SQL — тест `OperationsIntegrationTest.secretsNeverLogged`.

Поиск всех строк одного запроса:

```bash
docker compose logs app | grep '"requestId":"demo-lab9-001"'
```


> Разделы 18–21 перенесены из `docs/lab8/API_EXAMPLES.md` без изменений: веб-страницы, формы,
> HTMX и WebSocket в ЛР 9 не менялись (тесты `WebPagesIntegrationTest`, `WebSecurityIntegrationTest`,
> `WebSocketIntegrationTest` зелёные). Ответы в них сняты 2026-12-05 на jar ЛР 8. В ЛР 9 к каждому
> ответу страницы добавился заголовок `X-Request-Id`; проверка 2026-12-07 на контейнере:
> `GET /login` → 200, `GET /books` → 200, `GET /loans` без входа → 302 на `/login`.

## 18. ЛР 8: веб-страницы и кто их видит

Страницы обслуживает **веб-цепочка** безопасности (вход через форму, сессия, CSRF), REST API —
API-цепочка (JWT). Без входа защищённая страница перенаправляет на `/login`; вошедший без прав
получает страницу `error/403.html`. Пункты меню и кнопки, недоступные роли, не выводятся.

| Страница / запрос | Аноним | READER | LIBRARIAN | ADMIN | Что это |
|---|:-:|:-:|:-:|:-:|---|
| `GET /login`, `POST /login` | ✅ | ✅ | ✅ | ✅ | вход через форму (Spring Security) |
| `POST /logout` | — | ✅ | ✅ | ✅ | выход (нужен CSRF-токен) |
| `GET /` | → `/books` | → `/books` | → `/books` | → `/books` | перенаправление в каталог |
| `GET /books` | ✅ | ✅ | ✅ | ✅ | каталог: 10 книг, поиск по названию и автору; с `HX-Request` — фрагмент таблицы |
| `GET /books/{isbn}` | ✅ | ✅ | ✅ | ✅ | карточка книги |
| `GET/POST /books/new` | → login | 403 | ✅ | ✅ | форма добавления |
| `GET/POST /books/{isbn}/edit` | → login | 403 | ✅ | ✅ | форма редактирования |
| `DELETE /books/{isbn}` (HTMX) | → login | 403 | ✅ | ✅ | удаление строки каталога |
| `GET /loans`, `GET /loans/table` | → login | 403 | ✅ | ✅ | выдачи; таблица — для обновления по WebSocket |
| `POST /loans`, `POST /loans/{id}/return` (HTMX) | → login | 403 | ✅ | ✅ | выдача и возврат, ответ — таблица |
| `GET /reports`, `GET /reports/files/{name}` | → login | 403 | ✅ | ✅ | отчёты и скачивание CSV |
| `GET /me/loans` | → login | ✅ | 403 | 403 | «Мои книги» |
| `GET /ws` (WebSocket/STOMP) | → login | ✅ | ✅ | ✅ | `/topic/loans`, `/user/queue/notifications` |
| несуществующий путь | → login | 404 | 404 | 404 | `error/404.html` |
| статика `/css/**`, `/js/**`, `/webjars/**` | ✅ | ✅ | ✅ | ✅ | стили, `app.js`, HTMX 2.0.11, `@stomp/stompjs` 7.3.0 |

Учётки: администратор создаётся при старте из `ADMIN_USERNAME`/`ADMIN_PASSWORD`, читатель —
`POST /api/auth/register`, библиотекарь — `POST /api/admin/librarians` (раздел 3–4). Пароли в
примерах не приводятся. Команды ниже используют `curl` с файлом cookie (`-c`/`-b`) — так же,
как браузер хранит `JSESSIONID`. Заголовок `Accept: text/html` нужен, чтобы ошибки приходили
HTML-страницей (браузер шлёт его сам).

## 19. ЛР 8: вход, выход, ошибки, CSRF

### Страница входа

```bash
curl -i -c cookies.txt -H 'Accept: text/html' http://localhost:8098/login
```

```http
HTTP/1.1 200 
Set-Cookie: JSESSIONID=29C09C98DCE4700C483B97471CD11773; Path=/; HttpOnly
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
<main class="narrow">
    <h1>Вход</h1>
    
    
    <!-- th:action добавляет скрытое поле _csrf автоматически -->
    <form action="/login" method="post" class="form"><input type="hidden" name="_csrf" value="qo95dTMaGkKRTiJkP03m4XJyO2ehwVHXMhqBej2vELM7vUWTmOxMRwp7Lna8fkMHDWDShxFKFgbDoGL6AnjgSg_KdIRYj32k"/>
        <label>Имя пользователя
            <input type="text" name="username" autocomplete="username" required autofocus>
        </label>
        <label>Пароль
            <input type="password" name="password" autocomplete="current-password" required>
        </label>
        <button type="submit" class="button primary">Войти</button>
    </form>
    <p class="hint">Читатель регистрируется через <code>POST /api/auth/register</code>,
        библиотекаря создаёт администратор.</p>
</main>
```

Скрытое поле `_csrf` форма получает автоматически (`th:action`).

### Защищённая страница без входа → 302 на `/login`

```bash
curl -s -o /dev/null -w '%{http_code} %{redirect_url}\n' -H 'Accept: text/html' http://localhost:8098/loans
# 302 http://localhost:8098/login
```

### Вход через форму

```bash
CSRF=$(curl -s -b cookies.txt -c cookies.txt http://localhost:8098/login | grep -oE 'name="_csrf" value="[^"]+"' | cut -d'"' -f4)
curl -s -o /dev/null -w '%{http_code} %{redirect_url}\n' -b cookies.txt -c cookies.txt \
  -X POST http://localhost:8098/login --data-urlencode username=lib1 --data-urlencode password=*** --data-urlencode _csrf=$CSRF
# верно:   302 http://localhost:8098/books        (новый JSESSIONID — защита от фиксации сессии)
# неверно: 302 http://localhost:8098/login?error  (страница: «Неверное имя пользователя или пароль»)
```

### Выход

```bash
curl -s -o /dev/null -w '%{http_code} %{redirect_url}\n' -b cookies.txt -c cookies.txt \
  -X POST http://localhost:8098/logout --data-urlencode _csrf=$CSRF
# 302 http://localhost:8098/login?logout   (без _csrf — 403)
```

### Нет прав → страница 403

```http
HTTP/1.1 403 
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
<main class="narrow error-page">
    <p class="error-code">403</p>
    <h1>Доступ запрещён</h1>
    <p>У вас нет прав для этой страницы.</p>
    <p><a href="/books" class="button">В каталог</a></p>
</main>
```

### Запрос HTMX без CSRF-токена → 403

```http
HTTP/1.1 403 
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
```

HTMX получает токен из атрибута `hx-headers` на `<body>` (см. раздел 17) и шлёт его в
заголовке `X-CSRF-TOKEN` с каждым своим запросом.

### Cookie веб-сессии не открывает REST API

```http
HTTP/1.1 401 
WWW-Authenticate: Bearer
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
X-Frame-Options: DENY
Content-Type: application/problem+json

{"detail":"Требуется аутентификация: токен отсутствует, недействителен или истёк","instance":"/api/readers","status":401,"title":"Unauthorized"}
```

## 20. ЛР 8: каталог, формы, выдачи — ответы страниц и HTMX

### `GET /books` — каталог (библиотекарь)

На `<body>` — `hx-headers` с CSRF-токеном; у полей поиска — атрибуты HTMX; у строки — кнопки
«Изменить» и «Удалить» (читатель и аноним их не видят).

```html
HTTP/1.1 200 
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
<body hx-headers="{&quot;X-CSRF-TOKEN&quot;: &quot;lRPpVSfhNsQRMpR-Gco1EkDzLhNfIZaTRn155ll7iLIKS3bg9iPbZUTZBPw8A_BIeucBI3DAA3JrE6O-dxxL1WEauoZscxPR&quot;}">
<main>
    <div class="toolbar">
        <h1>Каталог</h1>
        <a href="/books/new" class="button primary">Добавить книгу</a>
    </div>

    
    <form id="search" class="search" action="/books" method="get">
        <input type="search" name="title" placeholder="Название" value=""
               hx-get="/books" hx-trigger="keyup changed delay:300ms, input changed delay:300ms, search"
               hx-target="#books-table" hx-swap="outerHTML" hx-include="#search" hx-push-url="true">
        <input type="search" name="author" placeholder="Автор" value=""
               hx-get="/books" hx-trigger="keyup changed delay:300ms, input changed delay:300ms, search"
               hx-target="#books-table" hx-swap="outerHTML" hx-include="#search" hx-push-url="true">
        <button type="submit" class="button">Найти</button>
    </form>
            <tr id="book-9785170906302">
                <td><a href="/books/9785170906302">Война и мир</a>
                    </td>
                <td>Л. Н. Толстой</td>
                <td>2015</td>
                <td>1 из 1</td>
                <td class="actions">
                    <a href="/books/9785170906302/edit" class="button small">Изменить</a>
                    
                    <button class="button small danger"
                            hx-delete="/books/9785170906302"
                            hx-confirm="Удалить книгу «Война и мир»?"
                            hx-target="closest tr" hx-swap="outerHTML">Удалить</button>
                </td>
            </tr>
```

### `GET /books?author=…` с `HX-Request: true` — только фрагмент таблицы

```bash
curl -i -b cookies.txt -H 'HX-Request: true' -G http://localhost:8098/books --data-urlencode 'author=толст'
```

```http
HTTP/1.1 200 
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
X-Frame-Options: DENY
Content-Type: text/html;charset=UTF-8

<div id="books-table">
        
        <table>
            <thead>
            <tr><th>Название</th><th>Авторы</th><th>Год</th><th>Свободно</th>
                <th></th></tr>
            </thead>
            <tbody>
            
            
            <tr id="book-9785170906302">
                <td><a href="/books/9785170906302">Война и мир</a>
                    </td>
                <td>Л. Н. Толстой</td>
                <td>2015</td>
                <td>1 из 1</td>
                <td class="actions">
                    <a href="/books/9785170906302/edit" class="button small">Изменить</a>
                    
                    <button class="button small danger"
                            hx-delete="/books/9785170906302"
                            hx-confirm="Удалить книгу «Война и мир»?"
                            hx-target="closest tr" hx-swap="outerHTML">Удалить</button>
                </td>
            </tr>
            
            </tbody>
        </table>
        
        
    </div>
```

Без `HX-Request` тот же адрес отдаёт страницу целиком (с макетом). Параметры поиска
сохраняются в ссылках «Назад/Вперёд»: `/books?page=1&title=&author=…`.

### `GET /books/{isbn}` — карточка

```html
<main>
    
    
    <p><a href="/books">← Каталог</a></p>
    <div class="card">
        <div>
            
            
            <div class="no-cover">Нет обложки</div>
        </div>
        <div>
            <h1>Java. Эффективное программирование</h1>
            <dl class="props">
                <dt>Авторы</dt><dd>Джошуа Блох</dd>
                <dt>Год</dt><dd>2019</dd>
                <dt>ISBN</dt><dd>9785446109149</dd>
                <dt>Свободно</dt><dd>2 из 2</dd>
            </dl>
            <div class="actions">
                <a href="/books/9785446109149/edit" class="button primary">Изменить</a>
            </div>
        </div>
    </div>
</main>
```

### `POST /books/new` — ошибки проверки остаются на форме, введённые значения сохраняются

```html
<input type="text" placeholder="978-5-4461-0914-9" id="isbn" name="isbn" value="978-0-13-468599-1">
            <span class="field-error">Укажите название</span>
                <span class="field-error">Год не раньше 1450</span>
                <span class="field-error">Не меньше одного экземпляра</span>
HTTP 200
```

### `POST /books/new` — успех: Post/Redirect/Get и одноразовое сообщение

```bash
curl -s -o /dev/null -w '%{http_code} %{redirect_url}\n' -b cookies.txt -c cookies.txt -X POST http://localhost:8098/books/new \
  --data-urlencode isbn=978-1-61729-454-5 --data-urlencode 'title=Spring in Action' --data-urlencode 'authors=Craig Walls' \
  --data-urlencode year=2022 --data-urlencode copies=1 --data-urlencode _csrf=$CSRF
# 302 http://localhost:8098/books/9781617294545
curl -s -b cookies.txt -c cookies.txt http://localhost:8098/books/9781617294545 | grep -o 'alert success">[^<]*'
# alert success">Книга «Spring in Action» добавлена
curl -s -b cookies.txt http://localhost:8098/books/9781617294545 | grep -c 'alert success'
# 0   — при повторном открытии сообщения нет
```

### `DELETE /books/{isbn}` (HTMX) — строка исчезает

```bash
curl -i -b cookies.txt -H 'HX-Request: true' -H "X-CSRF-TOKEN: $CSRF" -X DELETE http://localhost:8098/books/9780134685991
```

```http
HTTP/1.1 200 
Content-Type: text/html;charset=UTF-8

(пустое тело)
```

HTMX заменяет строку (`hx-target="closest tr"`, `hx-swap="outerHTML"`) пустым ответом. Если у
книги есть активные выдачи, ответ — та же строка с текстом «Нельзя удалить книгу … есть
активные выдачи».

### `POST /loans` (HTMX) — выдача: таблица + сообщение out-of-band

```bash
curl -i -b cookies.txt -H 'HX-Request: true' -H "X-CSRF-TOKEN: $CSRF" -X POST http://localhost:8098/loans \
  --data-urlencode cardNumber=R-00004 --data-urlencode isbn=978-5-4461-0914-9
```

```http
HTTP/1.1 200 
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
X-Frame-Options: DENY
Content-Type: text/html;charset=UTF-8

<div id="loans-table">
        
        <div id="loan-message" hx-swap-oob="true">
            
            <div class="alert success">Книга «Java. Эффективное программирование» выдана читателю R-00004 до 2026-12-19</div>
        </div>
        
        <table>
            <thead>
            <tr><th>№</th><th>Книга</th><th>Читатель</th><th>Выдана</th><th>Срок</th><th></th></tr>
            </thead>
            <tbody>
            <tr id="loan-1">
                <td>1</td>
                <td><a href="/books/9785446109149">Java. Эффективное программирование</a></td>
                <td>R-00004 · Айбек Токтоматов</td>
                <td>2026-12-05</td>
                <td><span>2026-12-19</span>
                    </td>
                <td><button class="button small" hx-post="/loans/1/return"
                            hx-target="#loans-table" hx-swap="outerHTML">Возврат</button></td>
            </tr>
            </tbody>
        </table>
    </div>
```

`<div id="loan-message" hx-swap-oob="true">` HTMX вставляет не в цель запроса, а в одноимённый
блок над формой; сама форма не перерисовывается.

### `POST /loans` (HTMX) — нарушение правила выдачи

```html
<div id="loans-table">
        
        <div id="loan-message" hx-swap-oob="true">
            <div class="alert error">Нет свободных экземпляров книги Война и мир </div>
            
        </div>
```

### `GET /me/loans` — «Мои книги» (читатель)

```html
<main>
    <h1>Мои книги</h1>
    <p class="hint">Билет R-00004 · Айбек Токтоматов</p>
    
    <table>
        <thead><tr><th>Книга</th><th>Выдана</th><th>Вернуть до</th><th>Статус</th></tr></thead>
        <tbody>
        <tr>
            <td><a href="/books/9785446109149">Java. Эффективное программирование</a></td>
            <td>2026-12-05</td>
            <td>2026-12-19</td>
            <td>
                
                
                <span>на руках</span>
            </td>
        </tr>
        </tbody>
    </table>
</main>
```

### `GET /reports` — отчёты (фрагмент)

```html
<main>
    <h1>Отчёты</h1>

    <h2>Популярные книги</h2>
    
    <table>
        <thead><tr><th>Книга</th><th>Выдач</th></tr></thead>
        <tbody><tr><td>Java. Эффективное программирование</td><td>1</td></tr><tr><td>Война и мир</td><td>1</td></tr><tr><td>Java. Библиотека профессионала</td><td>0</td></tr><tr><td>Чистый код</td><td>0</td></tr></tbody>
    </table>
```

## 21. ЛР 8: WebSocket

| Что | Значение |
|---|---|
| Точка подключения | `ws://localhost:8080/ws` (STOMP поверх WebSocket, без SockJS) |
| Кто может подключиться | только вошедший через форму (cookie `JSESSIONID` при рукопожатии) |
| Тема выдач | `/topic/loans` — `{"type":"ISSUED"|"RETURNED","loanId":1,"isbn":"…","title":"…","cardNumber":"R-00004"}` после фиксации транзакции |
| Личная очередь | `/user/queue/notifications` — `{"text":"Через 2 дня, 2026-12-07, нужно вернуть книгу «…»","isbn":"…","dueOn":"2026-12-07"}` только владельцу выдачи |

Рукопожатие без входа:

```bash
curl -s -o /dev/null -w '%{http_code} %{redirect_url}\n' -H 'Accept: text/html' http://localhost:8098/ws
# 302 http://localhost:8098/login
```

Проверка «две вкладки» (вручную, 2026-12-05): библиотекарь открыл `/loans` в двух вкладках
встроенного браузера, в первой выдал книгу — во второй строка появилась без перезагрузки
(STOMP-сообщение → `htmx.ajax GET /loans/table`). Автоматически то же проверяет
`WebSocketIntegrationTest` настоящим STOMP-клиентом.
