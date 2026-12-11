# Security Guide (Role A)

## 1. Контракт токена
| | |
|---|---|
| Выдаёт | `identity-service`, `POST /api/v1/auth/login` (email + password), ответ `{"accessToken": "..."}` |
| Алгоритм | HS256, секрет `JWT_SECRET` (>= 32 символов, `openssl rand -hex 32`), в коде и в Git его нет |
| Claims | `iss` = `nomadpack`, `sub` = userId (UUID), `roles` = `["ROLE_HIKER"]`, `iat`, `exp` |
| Срок | `JWT_EXPIRATION_MINUTES` (по умолчанию 60) |
| Заголовок | `Authorization: Bearer <token>` |

Роль в токене берётся из БД на момент входа. После смены роли пользователю нужно войти заново.

## 2. Кто что проверяет
- **Gateway** проверяет подпись, срок и issuer, без токена отдаёт 401 и пропускает только регистрацию, логин, swagger и health.
- **Каждый сервис** проверяет токен сам (`spring-boot-starter-oauth2-resource-server` + `TokenConfig` + `ServiceSecurity`). Заголовкам вроде X-User-Id не доверяем.

## 3. Проверка ролей
В `ServiceSecurity` сервиса должен стоять `@EnableMethodSecurity`, иначе `@PreAuthorize` молча не работает.
```java
@PreAuthorize("hasRole('ADMIN')")
@PreAuthorize("hasAnyRole('GUIDE','ADMIN')")   // префикс ROLE_ добавляется сам
```
Не используйте SpEL с именами параметров (`#id`): в родительском pom нет флага `-parameters`, имена не определятся.

## 4. Ownership (чужое = 403)
```java
// userId всегда из токена, не из тела запроса
UUID me = Ownership.userId(auth);                  // kz.nomadpack.common.security.Ownership
Trip trip = repo.find(id);                          // 404, если нет
Ownership.requireOwnerOrAdmin(auth, trip.ownerId()); // 403 для чужого
```
В контроллере достаточно параметра `Authentication auth` (или `@AuthenticationPrincipal Jwt jwt`, как в `WardrobeController`).
Для `Ownership` добавьте в pom сервиса зависимость `kz.nomadpack:common`.

## 5. Ошибки
401 и 403 отдаются как `application/problem+json` с полями `type`, `title`, `status`. В `@RestControllerAdvice` нельзя ловить `Exception` и `AccessDeniedException`, иначе 403 станет 500.

## 6. Тесты
```java
@WebMvcTest(MyController.class)
@Import({ServiceSecurity.class, TokenConfig.class})
@TestPropertySource(properties = "JWT_SECRET=test-secret-test-secret-test-secret-123")
class MyTest {
  mvc.perform(get("/api/...").with(jwt().jwt(j -> j.subject(userId.toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_HIKER")))).andExpect(status().isOk());
}
```
Нужны зависимости `spring-boot-starter-test` и `spring-security-test` (test scope). Образец: `identity-service/.../UserSecurityTest.java`.

## 7. Identity API
| Метод | Путь | Доступ |
|---|---|---|
| POST | `/api/v1/auth/register` | открыт, всегда `ROLE_HIKER` |
| POST | `/api/v1/auth/login` | открыт |
| POST | `/api/v1/auth/forgot-password` `{"email"}` | открыт, всегда 202 |
| POST | `/api/v1/auth/reset-password` `{"token","newPassword"}` | открыт, токен из письма |
| GET / PUT | `/api/v1/users/me` | любой вошедший |
| GET | `/api/v1/users/{id}` | владелец или ADMIN |
| GET | `/api/v1/users?page=&size=` | ADMIN, `content` + `page` |
| PATCH | `/api/v1/users/{id}/role` `{"role":"ROLE_GUIDE"}` | ADMIN, свою роль менять нельзя (409) |

Первый администратор: задайте `BOOTSTRAP_ADMIN_EMAIL` и `BOOTSTRAP_ADMIN_PASSWORD` в `.env` до старта identity.
Проверка: `python3 scripts/check_security.py` (для админских шагов экспортируйте те же две переменные).

## 8. CORS
Браузерный фронтенд обращается только к gateway. На gateway (`CorsConfig`) разрешён ровно один origin из `CORS_ALLOWED_ORIGIN`
(по умолчанию `http://localhost:3000`). Значения `*`, список через запятую, пусто или путь в URL запрещены, приложение не стартует.
Куки не используются, `allowCredentials` выключен. CORS обрабатывается до проверки JWT, поэтому preflight `OPTIONS` не получает 401.
В сервисах CORS не включаем, иначе заголовки задвоятся. Для другого фронтенда задайте `CORS_ALLOWED_ORIGIN=https://app.example.com` в `.env`.

## 9. Уровни тестов identity-service
| Уровень | Класс | Что проверяет |
|---|---|---|
| Unit (Mockito) | `AuthServiceTest` | валидация, BCrypt, дубликат = 409, выдача токена, одинаковый 401 |
| Slice (`@WebMvcTest`) | `UserSecurityTest` | роли, ownership, 401/403 как problem+json |
| Integration (Testcontainers) | `AuthFlowTest` | реальный PostgreSQL + Flyway + JWT, весь путь регистрация → вход → роли |
`AuthFlowTest` требует запущенный Docker, без него пропускается (так сборка образа не падает).

## 10. Забыли пароль
1. `POST /api/v1/auth/forgot-password` с email. Ответ всегда 202, по нему нельзя узнать, есть ли такой аккаунт.
2. Сервис создаёт случайный токен (32 байта), в БД кладёт только его SHA-256 хеш (`password_reset_token`), токен действует 30 минут, один активный токен на аккаунт, не чаще одного запроса в минуту.
3. Токен уходит пользователю через `PasswordResetNotifier`. В учебной сборке `LoggingPasswordResetNotifier` пишет ссылку в лог identity-service
   (`docker compose logs identity-service | grep "password reset"`). Для продакшена нужна своя реализация с отправкой письма; токен в логах там быть не должен.
4. `POST /api/v1/auth/reset-password` с токеном и новым паролем (8..72 байта): токен удаляется атомарно (одноразовый), пароль хешируется BCrypt, остальные токены аккаунта аннулируются.
   Слабый пароль отклоняется до проверки токена и токен не расходует.
5. Выданные JWT остаются действительными до истечения срока (stateless): после сброса пароля старые сессии живут максимум `JWT_EXPIRATION_MINUTES`.
Ссылка в письме ведёт на `nomadpack.password-reset.url` (по умолчанию `http://localhost:3000/reset-password`).
