# Налаштування Google (для етапу 2)

Щоб застосунок міг працювати з вашим Google Drive і Google Календарем, потрібен проєкт у Google Cloud з OAuth-клієнтом для Android. Це безкоштовно. Займає приблизно 10 хвилин.

## Дані застосунку

| Параметр | Значення |
|---|---|
| Назва пакета (package name) | `ua.kv.planner` |
| SHA-1 відбиток ключа підпису | `1C:C0:B7:87:7D:BD:A0:68:7A:8D:AB:48:F5:C8:C7:E0:64:22:A4:AB` |

## Кроки

1. Відкрийте https://console.cloud.google.com/ і увійдіть у свій Google-акаунт.
2. Угорі натисніть вибір проєкту → **New Project**. Назва, наприклад, `Planner`. Натисніть **Create** і виберіть цей проєкт.
3. **APIs & Services → Library.** Знайдіть і ввімкніть (**Enable**):
   - **Google Drive API**
   - **Google Calendar API**
4. **APIs & Services → OAuth consent screen** (або **Google Auth Platform → Branding**):
   - User type: **External** → **Create**.
   - App name: `Planner`, support email: ваша пошта, developer contact: ваша пошта. Збережіть.
   - У розділі **Audience / Test users** додайте свою Google-пошту як тестового користувача. Публікувати застосунок не потрібно: у режимі «Testing» він працює для тестових користувачів.
5. **APIs & Services → Credentials → Create credentials → OAuth client ID:**
   - Application type: **Android**.
   - Package name: `ua.kv.planner`.
   - SHA-1: значення з таблиці вище.
   - Натисніть **Create**.
6. Також створіть ще один **OAuth client ID** типу **Web application** (назва будь-яка, решту полів залиште порожніми). Він потрібен Android-входу Google, щоб отримати доступ до API.
7. Надішліть мені **Client ID** веб-клієнта (виглядає як `123456789-abc....apps.googleusercontent.com`). Це не секрет, його можна вставити в чат. **Client secret** надсилати не треба.
