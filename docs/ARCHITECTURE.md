# Sovereign Shell v9.0 — Карта проекта (что / где / как)

Практический справочник по устройству приложения **Sovereign Shell v9.0** (`applicationId = "com.sovereignshell.app"`, `namespace = "com.example"`, `versionCode = 10`, `versionName = "9.0.0"`).

---

## 1. Общая структура репозитория

| Путь | Назначение |
| --- | --- |
| `app/src/main/java/com/example/MainActivity.kt` | Точка входа, Compose UI-оболочка, 4 вкладки (`Chat`, `Models`, `Settings`, `Memory`), `SpeechRecognizer`, запрос разрешения `RECORD_AUDIO`, опрос телеметрии раз в 2.5 сек |
| `app/src/main/java/com/example/viewmodel/SovereignViewModel.kt` | Главный слой логики: состояние `SovereignUiState`, маршрутизация в `LOCAL JNI / TERMUX / PC AGENT`, потоковый TTS, синхронизация `memory.db`, конфликты, Quick Actions, загрузка GGUF в JNI |
| `app/src/main/java/com/example/model/ShellModels.kt` | Модели данных и перечисления (`ShellTab`, `TargetBackend`, `ShellMode`, `SttEngine`, `ConflictResolutionMode`, `GgufModelInfo`, `MemoryEntry`, `AppSettingsState`) |
| `app/src/main/java/com/example/model/DeviceRamHelper.kt` | Расчёт общего/свободного ОЗУ через `ActivityManager.MemoryInfo`, дефолтного `n_ctx` (`<=4 ГБ → 2048`, `6 ГБ → 3072`, `8+ ГБ → 4096`), рекомендуемой модели и проверок превышения ОЗУ |
| `app/src/main/java/com/example/security/SecureTokenStore.kt` | Шифрование PC Bearer Token через **Android Keystore (AES-256-GCM)** и разовая миграция старого открытого токена |
| `app/src/main/java/com/example/data/AppSettingsRepository.kt` | Работа с `SharedPreferences` (`sovereign_shell_prefs`), вызов `SecureTokenStore`, история чата (до 100 сообщений), пользовательские промпты и модели, каталог из 8 GGUF-моделей `DEFAULT_MODELS` |
| `app/src/main/java/com/example/data/MemoryDatabaseHelper.kt` | Локальная SQLite-база `memory.db` (таблица `facts`, WAL + `synchronous=NORMAL`, адаптивный `cache_size`: `-2000` для ≤4 ГБ / `-8000` для >4 ГБ), CRUD, разделение пользовательских записей и блоков `source = "readme"`, keyword-RAG |
| `app/src/main/java/com/example/data/ReadmeRagIndexer.kt` | Разбиение Markdown (`README.md`) на компактные блоки (до 520 символов) с `source = "readme"` |
| `app/src/main/java/com/example/network/LlmNetworkClient.kt` | HTTP-клиент OkHttp для `TERMUX` (обычный и SSE-стрим) и `PC AGENT` (`/api/v1/command`, `/api/v1/vision`, `/api/v1/memory/sync`, `/api/v1/memory`, `/health`) |
| `app/src/main/java/com/example/storage/ModelStorageManager.kt` | Работа с SAF-папкой моделей, скачивание `.gguf`, потоковая запись, расчёт и проверка SHA256 (с удалением файла при несовпадении) |
| `app/src/main/java/com/example/storage/ImageMediaHelper.kt` | Импорт фото для Vision (масштаб до 1024 px, JPEG качество 84), Base64-кодирование и сохранение в галерею (`Pictures/SovereignShell`) |
| `app/src/main/java/com/example/nativebridge/NativeLlamaBridge.kt` | Kotlin-обёртка над `libsovereign_llama.so`, `generateFlow(...)`, копирование SAF-модели во внутреннюю папку `files/gguf_models/` |
| `app/src/main/java/com/example/storage/VoskModelManager.kt` | Потоковая загрузка `vosk-model-small-ru-0.22.zip` (~45 МБ), проверка SHA-256 чанками, распаковка с защитой от Zip Slip в `filesDir/vosk_models/vosk-model-small-ru-0.22` (с удалением корневого префикса и временного `.zip`) |
| `app/src/main/java/com/example/nativebridge/VoskSttEngine.kt` | Kotlin-обёртка над `libsovereign_vosk.so` (офлайн STT, при отсутствии модели `am`/`conf` или `libvosk.so` используется Android STT) |
| `app/src/main/java/com/example/actions/QuickActionsHelper.kt` | Нативные действия без LLM: фонарик, время/дата, заметка, таймер, будильник, яркость, громкость, калькулятор |
| `app/src/main/java/com/example/actions/VoiceCommandInterceptor.kt` | Перехват голосовых команд до отправки в LLM |
| `app/src/main/java/com/example/audio/SfxPlayer.kt` | Воспроизведение 17 встроенных WAV-сигналов через `SoundPool` |
| `app/src/main/java/com/example/audio/StreamSentenceBuffer.kt` | Нарезка потока токенов на готовые предложения для озвучки Android TTS (удаляет `<think>...</think>`) |
| `app/src/main/java/com/example/telemetry/DeviceTelemetryMonitor.kt` | Чтение батареи, температуры / Thermal Status, ОЗУ и CPU |
| `app/src/main/java/com/example/ui/screens/` | `ChatScreen.kt`, `ModelsScreen.kt`, `SettingsScreen.kt`, `MemoryScreen.kt` |
| `app/src/main/java/com/example/ui/components/` | `QuickActionsBar.kt`, `SmithStyleCore.kt` (сфера), `TelemetryStatusStrip.kt` |
| `app/src/main/java/com/example/ui/theme/` | `Color.kt`, `Theme.kt`, `Type.kt`, `HudStyle.kt` (космический фон, скошенные углы консоли/ввода, вогнутая глубина, тактильные градиенты) |
| `app/src/main/cpp/` | `CMakeLists.txt`, `sovereign_llama_jni.cpp` (`libsovereign_llama.so`), `vosk_jni.cpp` (`libsovereign_vosk.so`) |
| `app/src/main/assets/` | `README.md` (копия для README RAG) и `sfx/*.wav` (17 локальных WAV-файлов) |
| `app/src/main/res/xml/` | `backup_rules.xml`, `data_extraction_rules.xml` (запрет бэкапов и переноса данных) |
| `docs/pc_bridge_example.py` | Минимальный FastAPI-сервер-пример для ПК (порт `8765`, SQLite `memory.db`) |
| `.github/workflows/android-build.yml` | CI-сборка APK: NDK `27.0.12077973`, CMake `3.22.1`, клонирование `llama.cpp`, optional Vosk, подписанный `assembleRelease` (при наличии Secrets) или fallback `assembleDebug` |

> **Почему `namespace` остался `com.example`, а `applicationId` — `com.sovereignshell.app`:**
> `applicationId` задаёт имя пакета установленного APK в системе Android. `namespace` сохраняет пакет `R`-класса, каталоги исходников и имена C++ JNI-функций (`Java_com_example_nativebridge_...`).

---

## 2. Где и что хранится на устройстве

| Тип данных | Где хранится | Шифрование / доступ | Бэкап |
| --- | --- | --- | --- |
| **PC Bearer Token** | Ключ AES-256-GCM внутри **Android Keystore** (`alias: sovereign_shell_bearer_key_v1`); шифротекст в `SharedPreferences("sovereign_secure_tokens")`, ключ `pc_auth_token_aes_gcm` (Base64: `[1 байт длина IV][IV][AES-GCM ciphertext]`) | Защищён Keystore (`AES/GCM/NoPadding`, tag 128 bit). При ошибке Keystore в открытый вид **не** сохраняется | Запрещён |
| **Обычные настройки** | `SharedPreferences("sovereign_shell_prefs")` (`MODE_PRIVATE`) — бэкенд, `termux_endpoint`, `pc_host`, `jni_threads/batch/context`, `system_prompt`, `agents_md_*`, `stt_engine`, `sfx_enabled`, `tts_enabled`, `verified_hashes_json`, `custom_models_json`, `chat_history_json` (последние 100 сообщений) | Приватный каталог приложения; старый открытый ключ `pc_auth_token` и ключи удалённых Piper/ImageGen вычищаются при старте | Запрещён |
| **База памяти и README RAG** | SQLite `memory.db` (таблица `facts`: `id`, `remote_id UNIQUE`, `title`, `fact`, `source`, `created_at`, `timestamp`, `updated_at`) | Приватная база приложения (`/data/user/0/com.sovereignshell.app/databases/memory.db`) | Запрещён |
| **Скачанные GGUF-модели** | Пользовательская папка через **SAF** (`OpenDocumentTree`), доступ по постоянному `takePersistableUriPermission` (R/W) | В выбранной пользователем папке; проверка SHA256 после скачивания | Запрещён |
| **Рабочая копия GGUF для JNI** | Внутренняя папка приложения: `filesDir/gguf_models/<fileName>` (копируется при нажатии «В JNI», если файл отсутствует или размер отличается) | Приватный каталог приложения | Запрещён |
| **Вложения Vision (фото)** | `filesDir/vision_attachments/vision_*.jpg` или `camera_*.jpg` (уменьшены до 1024 px, JPEG 84%) | Приватный каталог приложения; сохранение в галерею только по кнопке | Запрещён |
| **Встроенные SFX и справка** | `app/src/main/assets/sfx/*.wav` (17 файлов) и `app/src/main/assets/README.md` (внутри APK) | Только чтение из APK | Не требуется |
| **Ключи подписи сборки (CI)** | **GitHub Secrets** (`KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, `KEY_ALIAS`), временный файл `$RUNNER_TEMP/upload.keystore` удаляется шагом `always()` | В репозитории не хранятся | Управляются в GitHub |

**Запрет резервных копий и переноса:**
- `app/src/main/AndroidManifest.xml`: `android:allowBackup="false"`.
- `app/src/main/res/xml/backup_rules.xml`: исключены `database`, `sharedpref`, `file`.
- `app/src/main/res/xml/data_extraction_rules.xml`: исключены `database`, `sharedpref`, `file` в обоих блоках (`<cloud-backup>` и `<device-transfer>`).

**Миграция старого токена (`SecureTokenStore.migrateLegacyPlaintextIfNeeded`):**
1. При инициализации `AppSettingsRepository` читает старый ключ `pc_auth_token` из `sovereign_shell_prefs`.
2. Если в `sovereign_secure_tokens` ещё пусто — шифрует значение ключом из Android Keystore и сохраняет в `pc_auth_token_aes_gcm`.
3. Удаляет старый открытый ключ `pc_auth_token` из `sovereign_shell_prefs`.

**Секреты в `app/build.gradle.kts`:**
- `signingConfigs.release` берёт `KEYSTORE_PATH` (или `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD`, `KEY_PASSWORD` из переменных окружения; `keyAlias` зафиксирован как `"upload"`.
- В самом исходном коде приложения **нет** захардкоженных API-ключей.

---

## 3. Каналы связи и протоколы

Приложение **не** отправляет промпты в облачные LLM-сервисы и **не** использует режим Generate. Все сетевые и локальные каналы:

```text
                       ┌──────────────────────────┐
                       │    Sovereign Shell UI    │
                       │    (SovereignViewModel)  │
                       └─────────────┬────────────┘
                                     │
         ┌───────────────────────────┼───────────────────────────┐
         ▼                           ▼                           ▼
   ┌───────────┐              ┌────────────┐              ┌────────────┐
   │ LOCAL JNI │              │   TERMUX   │              │  PC AGENT  │
   │  (офлайн) │              │ (localhost)│              │  (LAN/VPN) │
   └─────┬─────┘              └──────┬─────┘              └──────┬─────┘
         │                           │                           │
 libsovereign_llama.so     HTTP POST (SSE stream)       HTTP POST / GET
 (llama.cpp, GGUF в RAM)   127.0.0.1:8080               <pcHost> (:8765 / :8000)
                           /v1/chat/completions         Authorization: Bearer ...
```

| Канал | Адрес / механизм | Что передаётся | Таймауты (OkHttp) |
| --- | --- | --- | --- |
| **LOCAL JNI** | Внутри процесса (`libsovereign_llama.so`, C++/NDK) | Промпт в формате ChatML / Llama 3 / Gemma 2-3 + токены обратно через `Flow<String>`. Сеть не используется. | — |
| **TERMUX** | По умолчанию `http://127.0.0.1:8080/v1/chat/completions` (OpenAI-совместимый) | JSON: `model: "local"`, `messages` (строгое чередование `user`/`assistant` для Gemma 3 Jinja), `temperature` (`0.25` для Code, `0.7` для Chat), `stream: true`. Для Vision добавляется `image_url` (`data:image/jpeg;base64,...`). | connect `15s`, read `180s`, write `45s` |
| **TERMUX (тест)** | `GET <base>/v1/models` | Проверка доступности сервера | connect `5s`, read `10s` |
| **PC AGENT (команды)** | `POST http://<pcHost>/api/v1/command` | `{"command": "...", "args": {}}` + заголовок `Authorization: Bearer <token>` (если задан) | connect `15s`, read `180s`, write `45s` |
| **PC AGENT (Vision)** | `POST http://<pcHost>/api/v1/vision` (fallback на `/api/v1/command` при 404/405) | `{"prompt": "...", "command": "...", "image_base64": "...", "mime_type": "image/jpeg"}` + Bearer | connect `15s`, read `180s`, write `45s` |
| **PC AGENT (память)** | `POST http://<pcHost>/api/v1/memory/sync` (fallback на `GET /api/v1/memory` при 404/405) | `pull_and_merge` и `commit` JSON со списком записей + Bearer | connect `15s`, read `180s`, write `45s` |
| **PC AGENT (тест)** | `GET http://<pcHost>/health` | Проверка связи + Bearer (если задан) | connect `5s`, read `10s` |
| **Скачивание моделей** | HTTPS (`https://huggingface.co/...`) | Прямая загрузка `.gguf` с проверкой 64-hex SHA256 (`expectedSha256` или `X-Linked-Etag` / `ETag`) | connect `20s`, read `120s` |
| **Голос (ввод/вывод)** | Android `SpeechRecognizer` / `Vosk JNI` → `VoiceCommandInterceptor` → Android `TextToSpeech` + `SoundPool` (17 WAV) | Локальное аудио, быстрые команды исполняются без LLM | — |

**Незашифрованный HTTP (`usesCleartextTraffic="true"`):**
- Разрешён в манифесте только ради `Termux` (`127.0.0.1`) и домашнего `PC Agent`.
- В **Settings → HTTP ENDPOINTS** под полем `PC Host` показывается предупреждение, если адрес не начинается с `https://`: *«HTTP для Termux (localhost) и PC Agent: трафик не шифруется, используйте домашнюю сеть или Tailscale.»*
- Рекомендация для удалённой сети: подключать телефон и ПК через **Tailscale** (WireGuard) либо поставить TLS/HTTPS reverse proxy перед PC Agent.

---

## 4. Как работает PC Agent (`docs/pc_bridge_example.py`)

Файл `docs/pc_bridge_example.py` — минимальный референсный сервер на FastAPI (по умолчанию `0.0.0.0:8765`), работающий с локальным SQLite `memory.db` (`facts(id, fact, created_at)`).

Реализованные эндпоинты в примере:
- `POST /api/v1/command` — принимает `{"command": "...", "args": {}}`, возвращает `{"reply": "..."}` (для `ping`/`status`/`статус` отвечает количеством фактов в `memory.db`).
- `GET /api/v1/memory` — возвращает все записи из `facts`.
- `POST /api/v1/memory/sync` — принимает `{"entries": [...]}`, добавляет новые уникальные записи (дедупликация по `fact.split().lower()`) и возвращает полный список из `facts`.
- `POST /api/v1/vision` — проксирует запрос в OpenAI-совместимый `VISION_OPENAI_URL` (по умолчанию `http://127.0.0.1:8080/v1/chat/completions`, например `llama-server --mmproj ...`).

> **Важно про реальный `mini_pc_agent.py`:**
> В эталонном примере `docs/pc_bridge_example.py` сейчас **нет** проверки заголовка `Authorization: Bearer <token>` и маршрута `GET /health` (кнопка «Тест» в Settings дёргает именно `GET /health`). Для боевого использования на ПК добавьте оба: проверку Bearer-токена из переменной окружения и лёгкий `/health → {"status": "ok"}`.

---

## 5. Как работает синхронизация памяти (`memory.db`)

Синхронизация запускается с вкладки **Memory** (`SovereignViewModel.syncMemory()`).

### Шаг 1 — Подготовка локальных записей
- Из `memory.db` берутся **только пользовательские записи** (`memoryDb.getUserEntries()`, где `source != "readme"`).
- Блоки справки **README RAG** (`source = "readme"`) **никогда не отправляются на ПК** и **не удаляются** при перезаписи (`memoryDb.replaceUserEntries(...)` делает `DELETE FROM facts WHERE source != 'readme'`).

### Шаг 2 — Запрос `pull_and_merge`
Приложение отправляет `POST http://<pcHost>/api/v1/memory/sync`:
```json
{
  "action": "pull_and_merge",
  "entries": [
    {
      "id": "...",
      "title": "...",
      "content": "...",
      "fact": "...",
      "source": "...",
      "timestamp": 1766000000000,
      "updatedAt": 1766000000000
    }
  ]
}
```
- Если сервер вернул `404` или `405`, клиент автоматически делает fallback на `GET /api/v1/memory`.
- Ответ парсится из массива `entries`, `records` или `facts`.

### Шаг 3 — Слияние и разрешение конфликтов
Записи сопоставляются по `id`:
1. Есть только на телефоне → сохраняется.
2. Есть только на ПК → добавляется.
3. Есть с обеих сторон, и нормализованный текст + заголовок совпадают → берётся запись с более свежим `updatedAt`.
4. Есть с обеих сторон, но содержимое различается:
   - **Last-Write-Wins**: автоматически побеждает запись с большим `updatedAt`.
   - **Ручное подтверждение**: запись попадает в `pendingMemoryConflicts`, и на вкладке **Memory** пользователь выбирает:
     - `KEEP_PHONE` — оставить версию телефона (обновив `updatedAt = now`);
     - `TAKE_PC` — взять версию ПК (обновив `updatedAt = now`);
     - `KEEP_BOTH` — сохранить обе (копия с ПК получает новый id `*_pc_<4 символа>` и суффикс `(ПК)`).

### Шаг 4 — Сохранение локально и `commit` на ПК
- Результат сохраняется в `memory.db` (`replaceUserEntries`), блоки `readme` остаются нетронутыми.
- Когда конфликтов нет (либо все решены вручную), приложение отправляет `POST http://<pcHost>/api/v1/memory/sync` с `"action": "commit"`, `"commit": true` и полным объединённым списком `entries`, затем сохраняет `memory_last_sync_time`.

---

## 6. Как работает контекст (System Prompt + AGENTS.md + RAG)

При отправке сообщения в **TERMUX** или **LOCAL JNI** системный промпт собирается в `LlmNetworkClient.buildEffectiveSystemPrompt(...)` из:
1. Активного пресета **System Prompt** (`Settings` или панель в `Chat`).
2. Содержимого **AGENTS.md** (если переключатель включён; ограничивается первыми 2400 символами).
3. Подсказки текущего режима (`VISION` или `CODE`).
4. Результатов **keyword-RAG** из `memory.db` (`searchRagContext`):
   - до **3** самых релевантных абзацев справки (`source = "readme"`), если нашлись совпадения по словам;
   - до **5** пользовательских фактов/заметок (`source != "readme"`), с fallback на 3 свежих записи.

Перед отправкой история чата проходит через `sanitizeAlternatingHistory(...)`, чтобы роли строго чередовались `user → assistant → user → assistant` (без ошибок Jinja-шаблонов Gemma 3).

---

## 7. Быстрый чек-лист диагностики

| Симптом | Что проверить |
| --- | --- |
| «Тест» в Settings возвращает 404 для PC Agent | В `pc_bridge_example.py` не добавлен `GET /health` — добавьте его или проверьте, что сервер слушает `0.0.0.0:8765` |
| Токен не проходит на ПК | Сверьте значение `PC Bearer Token` в Settings и убедитесь, что сервер проверяет заголовок `Authorization: Bearer <token>` |
| Не скачивается/удаляется `.gguf` | При несовпадении SHA256 `ModelStorageManager` автоматически удаляет битый файл; проверьте сеть и URL |
| Предупреждение о нехватке ОЗУ | Модель требует больше общего ОЗУ или файл занимает > 75% свободной ОЗУ; выберите меньшую модель (например, `qwen2.5-1.5b` / `3b`) и снизьте `n_ctx` до `2048` |
| Нет русского голоса в TTS | Установите русский голосовой пакет в настройках Google TTS (Спец. возможности → Синтез речи) |
| Release APK не собирается в GitHub Actions | Если секреты `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` не заданы, CI автоматически собирает debug APK |
