# Аудит: Синхронизация и запись в память (Sovereign Shell v11.3)

Короткий разбор **по фактическому коду** приложения: где и как устроена база `memory.db`, что попадает в промпт, что уходит на ПК при синхронизации и подтверждаются ли три твоих опасения.

---

## Короткий вердикт по 3 вопросам

| № | Твоё опасение | Статус | Короткий ответ |
|---|---|---|---|
| **1** | Черновики `staging` могут уходить на ПК и восприниматься как факты | **ДА — ПОДТВЕРЖДЕНО (критично)** | `syncMemory()` берёт `memoryDb.getUserEntries()`, который **не фильтрует `status = 'staging'`**. На ПК отправляется JSON **без полей `status`, `confidence`, `expires_at`, `generation_id`**, а `source` у `afterthought` — обычный `"dialog"`. При обратном импорте с ПК эти записи вообще молча превращаются в `verified` (`0.9`). |
| **2** | Автозапись памяти: модель пишет то, что потом возвращается в промпт | **ДА — ПОДТВЕРЖДЕНО (высокий риск)** | Все тумблеры Ambient Core **включены по умолчанию**. Черновики `staging` **не исключены** из `searchRagContext()` и попадают в промпт (особенно через fallback «3 последние записи»). Через 6 ч. «Глубокий сон» **без подтверждения человека** переводит все `staging` в `verified` (`0.9`). Плюс JSON tool calls (`SaveNote`, `SaveTodoJson`) пишут сразу в `verified` мимо карантина. |
| **3** | README в разделе синхронизации всё ещё называет схему `2` вместо `3` | **ДА — ПОДТВЕРЖДЕНО** | В `README.md` (строка 155) и `app/src/main/assets/README.md` (строка 155) указано `версия схемы 2`, тогда как в `MemoryDatabaseHelper.kt` (строка 665) `DB_VERSION = 3`, а вверху самого README (строка 7) написано `memory.db v3`. |

---

## 1. Где лежит код и схема данных

### Ключевые файлы
- **Схема SQLite, FTS5/BM25, карантин и GC:** `app/src/main/java/com/example/data/MemoryDatabaseHelper.kt`
- **Модель записи `MemoryEntry` и константы карантина:** `app/src/main/java/com/example/model/ShellModels.kt` (строки 111–134)
- **Настройки Ambient Core (тумблеры и дефолты):** `app/src/main/java/com/example/data/AmbientCorePreferences.kt`
- **Логика «Послесвечения» и фильтры (Hard Gate):** `app/src/main/java/com/example/ambient/AmbientCoreLogic.kt`
- **Фоновый воркер «Глубокий сон» (WorkManager, каждые 6 ч.):** `app/src/main/java/com/example/ambient/MemoryConsolidationWorker.kt`
- **Оркестрация памяти, промпта, синхронизации и tool calls:** `app/src/main/java/com/example/viewmodel/SovereignViewModel.kt`
- **HTTP-клиент синхронизации (`/api/v1/memory/sync`):** `app/src/main/java/com/example/network/LlmNetworkClient.kt` (строки 645–780)
- **Документация (с устаревшей версией схемы):** `README.md` и `app/src/main/assets/README.md`

### Схема `memory.db` (фактическая версия `DB_VERSION = 3`)

Таблица **`facts`**:
- Основные поля: `id`, `remote_id`, `title`, `fact`, `source` (по умолчанию `'dialog'`), `created_at`, `timestamp`, `updated_at`.
- Поля v3 (карантин):
  - `status TEXT DEFAULT 'staging'` (`'staging'` | `'verified'`)
  - `confidence REAL DEFAULT 0.4` (для `staging` = `0.4`, для `verified` = `0.9`)
  - `expires_at INTEGER DEFAULT 0` (`0` = бессрочно; для `staging` = `now + 36 ч`)
  - `generation_id TEXT` (UUID сообщения ассистента для отката при Retry)

Таблица **`memory_meta`**:
- `key`, `value` — хранит флаг `dirty` (`"1"` / `"0"`).

Индекс **`facts_fts`** (SQLite FTS5, `unicode61`):
- Индексирует `title`, `fact`, `source` через триггеры `facts_ai`, `facts_ad`, `facts_au`.

---

## 2. Как работает вся цепочка (поток данных)

```text
                ┌────────────────────────────────────────────────────┐
                │            ВСЕ ИСТОЧНИКИ ЗАПИСИ В memory.db         │
                ├────────────────────────────────────────────────────┤
                │ [А] Послесвечение (модель, LLM)   → staging (0.4)* │
                │ [Б] Глубокий сон (WorkManager 6ч) → reflection(0.9)│
                │     + слепой перевод всех staging → verified (0.9) │
                │ [В] JSON tool call (модель, LLM)  → verified (0.9) │
                │ [Г] Сводка при очистке чата       → verified (0.9) │
                │ [Д] Ручные действия / TODO / SMS  → verified (0.9) │
                │ [Е] Импорт RAG (.md/.txt/.py)     → source=readme/ │
                │     commands/notes/code/file:*    (НЕ идут на ПК)  │
                └─────────────────────────┬──────────────────────────┘
                                          ▼
                                 SQLite memory.db (v3)
                       ┌──────────────────┴──────────────────┐
                       ▼                                     ▼
        searchRagContext() -> промпт          getUserEntries() -> syncMemory()
        • Ищет И verified, И staging!         • Отсеивает ТОЛЬКО RAG-источники
        • Вес BM25: (0.5 + confidence)          и просроченные expires_at < now
          verified: ×1.4, staging: ×0.9       • НЕ отсеивает staging!
        • Fallback: до 3 самых свежих         • POST /api/v1/memory/sync шлёт
          записей (включая новые staging!)      ТОЛЬКО id, title, content, fact,
                                                source, timestamp, updatedAt
```

*\*Если пользователь выключит подтумблер «Карантин памяти» (`quarantineEnabled = false`), «Послесвечение» сразу пишет `status = 'verified'`, `confidence = 0.9`, `expires_at = 0`.*

---

## 3. Подробный разбор каждого из 3 рисков

### Риск 1. Утечка черновиков `staging` на ПК (подтверждено, критично)

По шагам, как это происходит сейчас:

1. **Создание черновика** (`SovereignViewModel.kt:585-597`):
   - `id = "afterthought_<UUID>"`
   - `source = "dialog"` *(не `"staging"` и не `"afterthought"` — по `source` нельзя отличить догадку от обычной записи)*
   - `status = "staging"`, `confidence = 0.4`, `expiresAt = now + 36h`
2. **Сбор записей для отправки на ПК** (`SovereignViewModel.kt:2429`):
   - Вызывается `memoryDb.getUserEntries()`.
   - В `MemoryDatabaseHelper.kt:233-235`:
     ```kotlin
     fun getUserEntries(): List<MemoryEntry> {
         return getAllEntries().filterNot { ReadmeRagIndexer.isRagSource(it.source) }
     }
     ```
   - `getAllEntries()` отфильтровывает только **просроченные** (`expires_at < now`). Фильтра `status != 'staging'` **нет**.
3. **Сериализация JSON на ПК** (`LlmNetworkClient.kt:656-664` и `717-725`):
   - Отправляются только поля: `id`, `title`, `content`, `fact`, `source`, `timestamp`, `updatedAt`.
   - Поля `status`, `confidence`, `expires_at`, `generation_id` **не передаются вообще**.
   - **Вывод:** ПК получает догадку модели с `source = "dialog"` и физически не может понять, что это неподтверждённый черновик.
4. **Обратный эффект при слиянии (тихая «легализация» черновика)**:
   - В `syncMemory()` (строка 2481) и `resolveMemoryConflict()` (строка 2558) вызывается `memoryDb.replaceUserEntries(sortedMerged)`.
   - Если запись вернулась с ПК, `parseRemoteMemoryEntries()` (`LlmNetworkClient.kt:773-780`) создаёт `MemoryEntry(...)` без указания `status`, `confidence`, `expiresAt`.
   - По умолчанию в `MemoryEntry` стоят **`status = STATUS_VERIFIED`**, **`confidence = DEFAULT_VERIFIED_CONFIDENCE (0.9)`**, **`expiresAt = 0L`**.
   - **Итог:** черновик, прошедший через ПК, навсегда теряет статус `staging` и становится вечным проверенным фактом `verified`.
5. **Ограничение в `commitMemoryToPc()`**:
   - На втором шаге (`action = "commit"`) на ПК снова отправляется весь список `sortedMerged` без фильтрации `staging` и без метаданных карантина.

---

### Риск 2. Автозапись памяти и самоотравление промпта (подтверждено, высокий риск)

Что сейчас может записывать данные в `memory.db` **без явного нажатия «Сохранить»**:

| Канал записи | Где в коде | По умолчанию | Что ставит | Проверка человеком |
|---|---|---|---|---|
| **Послесвечение (`afterthought`)** | `SovereignViewModel.kt:546-601`, `1821-1826` | **ВКЛ** (`AmbientCorePreferences.kt:21-24`) | `staging`, `0.4`, TTL 36ч, `source="dialog"` (или `verified`, `0.9`, если карантин выключен) | Нет |
| **Глубокий сон (`MemoryConsolidationWorker`)** | `MemoryConsolidationWorker.kt:65-116` | **ВКЛ** (каждые 6ч на зарядке, `< 38 °C`) | Создаёт сводку `source="reflection"`, `verified`, `0.9` **и** вызывает `promoteStagingToVerified()` для **всех** суточных `staging` | Нет |
| **JSON tool call от модели (`SaveNote`, `SaveTodoJson`)** | `SovereignViewModel.kt:1802-1804`, `3013-3026` | Активен, если модель вернула валидный JSON tool call | **Сразу `verified`, `0.9`, `expiresAt=0`**, мимо карантина | Нет |
| **Сводка при очистке чата** | `SovereignViewModel.kt:480-502` | По кнопке очистки | `source="note"`, `verified`, `0.9` (последние 6 сообщений) | По факту нажатия кнопки |
| **Шорткаты TODO / SMS / вставка из буфера** | `SovereignViewModel.kt:616-636`, `1457-1510` | По команде/кнопке | `todo_json` / `sms_json`, `verified`, `0.9` | Инициирует пользователь |

**Почему ошибки и чужой текст (prompt injection) могут закрепиться:**

1. **Слабый Hard Gate в «Послесвечении»** (`AmbientCoreLogic.kt:46-59`):
   - Проверяется только `length >= 8`, отсутствие слов `"ошибка"`, `"недостаточно данных"`, `"не могу выполнить"` и префиксов `[jni` / `ошибка (`.
   - В `SovereignViewModel.kt:556` параметр `isQuickActionOrSmallTalk = false` захардкожен, то есть фильтр small talk фактически не передаётся.
   - Если в вопросе был чужой текст (вставленный документ, SMS, вывод терминала) и модель его пересказала в ответе, `afterthought` может сохранить этот текст как «факт».
2. **Обход карантина через JSON tool call**:
   - Если прикреплённый файл или чужой текст спровоцирует модель выдать JSON для `SaveNote` или `SaveTodoJson`, `handleModelToolCall()` запишет его напрямую как `verified` (`0.9`, бессрочно).
3. **`staging` всё равно попадает в промпт**:
   - В `MemoryDatabaseHelper.kt:552-563` SQL-запрос FTS5 **не исключает `staging`**, а только понижает вес: `bm25(...) * (0.5 + confidence)`.
   - Если совпадений среди `verified` мало (`topUser.size < maxUserFacts`), строка `511` берёт **`getUserEntries().take(3)`** — это **3 самые свежие записи** по `updated_at DESC`. Свежесозданный `staging`-черновик попадает в промпт гарантированно.
4. **Автоматическое повышение до `verified` во сне**:
   - `MemoryConsolidationWorker` (строка 115) не перепроверяет факты — он **повышает все** `staging`-записи за последние 24 часа в `verified` (`0.9`, `expires_at = 0`).
   - Даже если JNI-модель не загружена, воркер просто склеивает черновики через `" • "` и сохраняет это как `verified`-запись `source = "reflection"`.
5. **Единственный работающий откат — кнопка Retry**:
   - `rollbackByGenerationId(id)` вызывается в `retryLastRequest()` (`SovereignViewModel.kt:2874`) и удаляет `staging` только для отброшенного последнего ответа. Если нажать «Повтор» уже после «Глубокого сна» — запись уже `verified`, и откат её не удалит.

---

### Риск 3. Рассинхрон документации README (подтверждено)

Где именно устаревшая информация:
- **`README.md`, строка 155** и **`app/src/main/assets/README.md`, строка 155**:
  > `...версия схемы 2` — фактически в коде `DB_VERSION = 3` (таблицы `facts` + `memory_meta` + 4 новые колонки карантина).
- **`README.md`, строка 162** и **`app/src/main/assets/README.md`, строка 162**:
  > `Блоки README RAG (source = "readme") в синхронизацию с ПК не включаются.`
  - Фактически не включаются все RAG-источники (`readme`, `commands`, `notes`, `code`, `file:*`), а вот про **`staging`** вообще ничего не сказано — и по коду они сейчас **включаются** в отправку на ПК.
- **Противоречие внутри одного файла:** в `README.md` строка 7 пишет `memory.db v3`, а строка 155 того же файла — `версия схемы 2`.

---

## 4. Что я рекомендую исправить в первую очередь (приоритет)

1. **P0 — Закрыть утечку `staging` на ПК:**
   - В `MemoryDatabaseHelper` сделать отдельный метод `getEntriesForPcSync()` (или параметр `includeStaging: Boolean = false` в `getUserEntries()`), который строго исключает `status = 'staging'`.
   - При локальном слиянии в `syncMemory()` не затирать локальные `staging`-записи через `replaceUserEntries(sortedMerged)` — сохранять их отдельно или не удалять при `sync`.
   - В `LlmNetworkClient` явно передавать `status` и `confidence` в JSON на ПК (и читать их обратно в `parseRemoteMemoryEntries()`), а также сменить `source` у `afterthought` на `"afterthought"`.
2. **P1 — Убрать «тихое» закрепление ошибок и чужого текста:**
   - **Не подмешивать `staging` в промпт по умолчанию** (в `searchRagContext()` добавить `AND COALESCE(f.status, 'verified') = 'verified'`), либо вынести это в отдельный выключенный по умолчанию тумблер.
   - В «Глубоком сне» **не продвигать** `staging` в `verified` вслепую — вместо этого помечать их как ожидающие подтверждения (или делать в UI вкладки **Memory** кнопку «Подтвердить ✓ / Удалить ✕» на каждой `staging`-карточке).
   - Сделать `afterthoughtEnabled` (и/или `deepSleepEnabled`) **выключенным по умолчанию** (opt-in) либо показывать явный баннер/подтверждение.
   - `SaveNote` / `SaveTodoJson` из model-initiated tool calls писать **в карантин `staging`**, а не напрямую в `verified`, и игнорировать tool calls, когда в текущем запросе был прикреплён внешний файл / текст из буфера.
3. **P2 — Починить `README.md` и `app/src/main/assets/README.md`:**
   - Обновить версию схемы в разделе синхронизации с `2` на `3`.
   - Явно описать, что именно уходит на ПК (только `verified` пользовательские записи), а что остаётся строго на телефоне (RAG `readme`/`commands`/`notes`/`code`/`file:*` и черновики `staging`).
