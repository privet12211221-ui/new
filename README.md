# VoyWho — Android Telegram Caller ID

**Работает в фоновом режиме.** При входящем звонке — автоматически показывает Telegram-профиль звонящего (фото, имя, @username, bio, номер).

## Функции
- 📞 Перехват входящих звонков в фоне (ForegroundService + BroadcastReceiver)
- 💬 Поиск по Telegram через TDLib (importContacts + searchUserByPhoneNumber)
- 🪟 Всплывающее окно поверх экрана звонка
- 📋 Копирование каждого поля по отдельности
- 📜 История всех звонков с деталями
- 🔍 Ручной поиск номера для теста
- 🔄 Автозапуск после перезагрузки телефона

---

## Шаг 1: Добавить API ключи Telegram

Открыть: `app/src/main/java/com/example/easytdlib/engine/TelegramManager.kt`

Строки 47–48:
```kotlin
private val apiId   = 12345678       // ← ваш api_id (целое число)
private val apiHash = "abcdef123456" // ← ваш api_hash (строка)
```
Получить: https://my.telegram.org → API Development Tools → Create application

---

## Шаг 2: Открыть в Android Studio

```
File → Open → выбрать папку: /Users/orifabdullayev/Desktop/tele
```
Дождаться Gradle Sync (1–3 мин).

---

## Шаг 3: Запустить на телефоне

1. Подключить Android телефон по USB
2. Включить **Отладку по USB** (Настройки → Для разработчиков)
3. Нажать ▶️ **Run** в Android Studio

---

## Шаг 4: Разрешения при первом запуске

1. Разрешить **"Телефон"** (READ_PHONE_STATE)
2. Разрешить **"Уведомления"**
3. В Settings-вкладке нажать **"Выдать разрешение overlay"** → разрешить в системных настройках

---

## Сборка APK через терминал

```bash
cd /Users/orifabdullayev/Desktop/tele
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

---

## Архитектура приложения

```
Входящий звонок
    ↓
CallReceiver (BroadcastReceiver — PHONE_STATE_RINGING)
    ↓ сохраняет в историю + запускает lookup
CallListenerService (ForegroundService — всегда активен)
    ↓ lookupPhoneNumber()
TelegramManager (TDLib — importContacts / searchUserByPhoneNumber)
    ↓ результат (имя, username, bio, фото)
OverlayService → всплывающая карточка поверх звонка
CallHistoryStore → SharedPreferences JSON история
```

## После первого запуска

При первом старте нужно войти в Telegram:
1. Ввести номер телефона
2. Ввести код из приложения Telegram
3. (если есть 2FA) ввести пароль

После входа приложение будет работать автоматически в фоне.