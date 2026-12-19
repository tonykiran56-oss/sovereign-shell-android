# Sovereign Shell v6.0

Android-клиент в стиле кибер-терминала (Jetpack Compose + Material 3, тёмный интерфейс `#090E14` с голографическим ядром `SmithStyleCore`) и тремя бэкендами:

- **LOCAL JNI** — встроенный нативный движок `libsovereign_llama.so` (NDK + CMake + JNI-мост к `llama.cpp`, `-O3`) для запуска `.gguf` прямо внутри APK;
- **TERMUX** — OpenAI-совместимый локальный HTTP-сервер (`http://127.0.0.1:8080/v1/chat/completions`) с потоковым SSE и Vision (`--mmproj`);
- **PC AGENT** — удалённое выполнение команд (`:8765` / `:8000`), Vision, генерация изображений и синхронизация SQLite-памяти (`memory.db`) с ПК.

---

## Что нового в v6.0 (Этап 1: Streaming TTS + Retry/Stop + Quick Actions)

- **Потоковый TTS (Streaming)**:
  - `NativeLlamaBridge.generateFlow()` и `LlmNetworkClient.sendTermuxChatStream()` (SSE `"stream": true`) отдают токены потоком `Flow<String>`;
  - `StreamSentenceBuffer` на лету вырезает блоки рассуждений `<think>...</think>`, системные теги `[...]` и спецтокены, защищает от ложных разрывов (`т.е.`, `10.00`, сокращения, инициалы) и отправляет готовые предложения в `Channel<String>`;
  - фоновый воркер озвучивает фразы по очереди через `PiperTtsEngine` (`AudioTrack MODE_STREAM` + амплитуда в `SmithStyleCore`) или Android `TextToSpeech` — речь начинается уже через 1–2 предложения, пока модель ещё генерирует.
- **Retry и Stop (кнопки и голосовые команды)**:
  - **Retry** («повтори», «заново», «retry» или чип **Повтор**): удаляет последний ответ `assistant` и повторно отправляет последний запрос пользователя **без выгрузки модели** (KV-кэш сохраняется);
  - **Stop** («стоп», «хватит», «stop» или красная кнопка стоп): мгновенно прерывает JNI/SSE-генерацию, очищает очередь `Channel` и останавливает `AudioTrack` / `TextToSpeech`.
- **Quick Actions (9 быстрых чипов без LLM)**:
  - горизонтальный `LazyRow` над строкой ввода — работает мгновенно даже без загруженной модели:
    - **Время** (дата, время, день недели + озвучка);
    - **Заметка** (ручной ввод или 1-клик из буфера обмена → `memory.db`, `source = "note"`);
    - **Таймер** (`5 / 15 / 30 мин` или свой ввод → системные часы);
    - **Фонарик** (`CameraManager.setTorchMode`);
    - **Яркость** (`15% / 50% / 100% / Авто` + слайдер без `WRITE_SETTINGS`);
    - **Звук** (**Тише / Mute / Громче**);
    - **Калькулятор** (системный калькулятор);
    - **Будильник** (пресеты `07:00`, `07:30`, `08:00`, `09:00`);
    - **Повтор** (Retry последнего запроса).

### Ранее в v5.0 (сохранено и улучшено)
- **LOCAL JNI настройки в Settings**: слайдер `n_threads` (`1–8`, по умолчанию = физ. ядра), `n_batch` (`128 / 256 / 512`), `n_ctx` (`2048 / 3072 / 4096`) и кнопка **«Выгрузить из RAM»**.
- **Быстрый JNI (`-O3 -DNDEBUG`)**, `use_direct_io=false` для SAF, автошаблоны **Gemma 2/3**, **Llama 3**, **ChatML**, таймаут 90 с и автофикс чередования ролей в Termux.
- **Верхняя панель телеметрии**: температура и заряд (`BatteryManager` / `PowerManager.currentThermalStatus`), ОЗУ + полоска (`ActivityManager.MemoryInfo`), CPU/Runtime heap.
- **Сфера `SmithStyleCore`**: зелёный цвет + 3 расходящиеся волны при `LISTENING`, золотой при `THINKING`, циан при `SPEAKING`/ожидании, скорость вращения дуг от RMS.
- **Локальная SQLite `memory.db` + keyword RAG**, импорт **`AGENTS.md`**, пресеты PC Agent `:8765` / `:8000`, **Piper ONNX TTS** + **Vosk Offline STT** JNI, **Vision** (`--mmproj` / `/api/v1/vision`) и **Generate** (`SD WebUI` / `PC Agent` / `OpenAI Flux`).

---

## Структура проекта

```text
.
├── .github/workflows/
│   └── android-build.yml                     # CI v6.0: sdkmanager, NDK 27, CMake 3.22.1, llama.cpp, ONNX, Vosk, APK
├── docs/
│   └── pc_bridge_example.py                  # FastAPI-мост для ПК (0.0.0.0:8765)
├── app/
│   ├── build.gradle.kts                      # v6.0.0 (versionCode=6), ABI (arm64-v8a, x86_64), CMake + jniLibs
│   └── src/
│       ├── test/java/com/example/
│       │   └── StreamSentenceBufferTest.kt   # Тесты потокового фильтра <think>/[...]/сокращений
│       └── main/
│           ├── AndroidManifest.xml           # INTERNET, RECORD_AUDIO, SET_ALARM, queries
│           ├── cpp/
│           │   ├── CMakeLists.txt            # libsovereign_llama.so (-O3), libsovereign_piper.so, libsovereign_vosk.so
│           │   ├── sovereign_llama_jni.cpp   # JNI llama.cpp (n_ctx, n_batch, n_threads, UTF-8, таймаут 90с)
│           │   ├── piper_jni.cpp             # JNI Piper TTS (ONNX Runtime C++ API)
│           │   └── vosk_jni.cpp              # JNI Vosk офлайн STT (fallback на Android STT)
│           └── java/com/example/
│               ├── MainActivity.kt           # Edge-to-edge, фон #090E14, телеметрия, вкладки, STT
│               ├── actions/QuickActionsHelper.kt
│               ├── audio/StreamSentenceBuffer.kt
│               ├── telemetry/DeviceTelemetryMonitor.kt
│               ├── nativebridge/             # NativeLlamaBridge (Flow), PiperTtsEngine (stopPlayback), VoskSttEngine
│               ├── data/                     # AppSettingsRepository, MemoryDatabaseHelper (SQLite RAG)
│               ├── model/ShellModels.kt
│               ├── network/LlmNetworkClient.kt # SSE sendTermuxChatStream + PC Agent + SD/Flux
│               ├── storage/                  # ImageMediaHelper, ModelStorageManager
│               ├── viewmodel/SovereignViewModel.kt # Streaming TTS Channel, Retry/Stop, Quick Notes
│               └── ui/
│                   ├── components/           # SmithStyleCore, TelemetryStatusStrip, QuickActionsBar
│                   ├── screens/              # ChatScreen, ModelsScreen, SettingsScreen, MemoryScreen
│                   └── theme/                # Color.kt, Theme.kt, Type.kt
└── README.md
```

---

## Быстрый старт

### 1. PC Bridge (`0.0.0.0:8765`)
```bash
pip install fastapi uvicorn requests
python docs/pc_bridge_example.py
```

### 2. Termux (`llama-server`)
```bash
llama-server -m <model.gguf> --host 127.0.0.1 --port 8080
# Для Vision:
llama-server -m <model.gguf> --mmproj <mmproj.gguf> --host 127.0.0.1 --port 8080
```

### 3. Локальная сборка и тесты
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest --tests com.example.ExampleUnitTest --tests com.example.StreamSentenceBufferTest
```

### 4. GitHub Actions
Используйте актуальный `.github/workflows/android-build.yml` — артефакт публикуется как `sovereign-shell-v6.0-debug-apk`.

---

## Частые проблемы

| Симптом | Решение |
|---|---|
| `Failed to find package 'tools'` в GitHub Actions | Удалите шаг `android-actions/setup-android@v3` и возьмите актуальный `.github/workflows/android-build.yml` |
| `validateSigningDebug: debug.keystore not found` | Убедитесь, что в workflow есть шаг `Generate debug.keystore if missing` |
| `Jinja Exception: Conversation roles must alternate` | Автоматически исправлено чередованием ролей `user/assistant` |
| Долгая генерация в `LOCAL JNI` | Включены `-O3 -DNDEBUG`, автошаблон Gemma/Llama/ChatML, настройки `n_threads`/`n_batch`/`n_ctx` и таймаут 90 с |
| Vosk показывает `JNI READY (FALLBACK)` | Без `libvosk.so` приложение автоматически использует Android STT |
