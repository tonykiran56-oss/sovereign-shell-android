# Sovereign Shell v5.0

Android-клиент в стиле кибер-терминала (Jetpack Compose + Material 3, тёмный интерфейс `#090E14` с голографическим ядром `SmithStyleCore`) и тремя бэкендами:

- **LOCAL JNI** — встроенный нативный движок `libsovereign_llama.so` (NDK + CMake + JNI-мост к `llama.cpp`, сборка с `-O3`) для запуска `.gguf` прямо внутри APK;
- **TERMUX** — OpenAI-совместимый локальный HTTP-сервер (`http://127.0.0.1:8080/v1/chat/completions`), включая мультимодальный Vision с `--mmproj`;
- **PC AGENT** — удалённое выполнение команд (`:8765` / `:8000`), Vision, генерация изображений и синхронизация SQLite-памяти (`memory.db`) с ПК.

---

## Что нового в v5.0

- **Оптимизированный LOCAL JNI (`llama.cpp`)**:
  - принудительная компиляция с `-O3 -DNDEBUG` даже в `debug` APK (ускорение инференса на CPU в 10–20×);
  - отключение `use_direct_io` для SAF-файлов на Android (совместимость со смещениями);
  - автоопределение формата промпта **Gemma 2/3** (`<start_of_turn>`), **Llama 3** (`<|start_header_id|>`) и **ChatML** (`<|im_start|>`);
  - стоп-маркеры (`<end_of_turn>`, `<|im_end|>`, `<|eot_id|>`, `</s>`), буферизация UTF-8 для кириллицы и сторожевой таймаут **90 с**;
  - автосовместимость с legacy и актуальным API `llama.cpp` в `CMakeLists.txt` (`use_mmap`, `use_direct_io`, 4/5/9-аргументный `llama_sampler_init_penalties`).
- **Исправление Termux Jinja Exception**: строгая санитизация истории с чередованием ролей `user/assistant/user/assistant` (устраняет ошибку `Conversation roles must alternate` на `gemma-3-4b-it`).
- **Локальная SQLite `memory.db` + RAG**: однократная миграция из `SharedPreferences`, хранение в таблице `facts` (совместимо с `sync_to_phone.py`), keyword RAG-поиск по кириллице и латинице и синхронизация с ПК через `/api/v1/memory/sync` (`Last-Write-Wins` / ручное подтверждение конфликтов).
- **`AGENTS.md` (правила модели)**: импорт файла `AGENTS.md` через SAF (`OpenDocument`), переключатель включения и ручное редактирование строк в **Settings** с автоматической подстановкой в system prompt для Termux и LOCAL JNI.
- **Пресеты PC Agent `:8765` и `:8000`**: быстрое переключение порта `mini_pc_agent` (`:8765`) и `FastAPI` (`:8000`), эталонный мост `docs/pc_bridge_example.py` по умолчанию слушает `0.0.0.0:8765`.
- **Голос (Piper ONNX TTS + Vosk Offline STT)**:
  - `libsovereign_piper.so` (ONNX Runtime C++ API) + SAF-выбор папки с `.onnx`/`.json`, регулировка скорости/тона и fallback на Android TTS;
  - `libsovereign_vosk.so` (`vosk_jni.cpp` + `VoskSttEngine.kt`) с загрузкой `vosk-android` в CI и безопасным fallback на Android `SpeechRecognizer`.
- **Телеметрия и живой визуал ядра**:
  - верхняя панель показывает температуру и заряд батареи (`BatteryManager` / `PowerManager.currentThermalStatus`), ОЗУ (текст + мини-полоска через `ActivityManager.MemoryInfo`) и нагрузку CPU (`/proc/stat` или ядра + heap через `Runtime`);
  - сфера `SmithStyleCore` меняет цвет и скорость вращения дуг по состоянию (зелёный + 3 расходящиеся звуковые волны при `LISTENING`, золото при `THINKING`, циан при `SPEAKING`/ожидании) с реакцией на RMS.
- **Vision и Generate**:
  - **Vision**: zero-permission выбор из **Галереи** (`PickVisualMedia`) и съёмка с **Камеры** (`TakePicturePreview`), JPEG Base64 → Termux `--mmproj` или PC `/api/v1/vision`;
  - **Generate**: **SD WebUI / A1111** (`/sdapi/v1/txt2img`), **PC Agent** (`/api/v1/generate`) и **OpenAI / Flux** (`/v1/images/generations`), выбор размера/шагов/negative prompt, просмотр на весь экран и сохранение в `Pictures/SovereignShell` через `MediaStore`.
- **Стабильный GitHub Actions CI**: прямой вызов `sdkmanager` (без устаревшего пакета `tools` из `android-actions/setup-android@v3`), автоматическая генерация `debug.keystore`, клон `llama.cpp`, загрузка ONNX Runtime и best-effort загрузка Vosk.

---

## Структура проекта

```text
.
├── .github/workflows/
│   └── android-build.yml                     # CI v5.0: sdkmanager, NDK 27, CMake 3.22.1, llama.cpp, ONNX, Vosk, APK
├── docs/
│   └── pc_bridge_example.py                  # FastAPI-мост для ПК (0.0.0.0:8765: /command, /memory/sync, /vision, /generate)
├── app/
│   ├── build.gradle.kts                      # v5.0.0 (versionCode=5), ABI (arm64-v8a, x86_64), CMake + jniLibs
│   └── src/main/
│       ├── AndroidManifest.xml               # INTERNET, RECORD_AUDIO, usesCleartextTraffic, adjustResize
│       ├── cpp/
│       │   ├── CMakeLists.txt                # libsovereign_llama.so (-O3), libsovereign_piper.so, libsovereign_vosk.so
│       │   ├── sovereign_llama_jni.cpp       # JNI-мост llama.cpp (UTF-8, use_direct_io=false, стоп-маркеры, таймаут 90с)
│       │   ├── piper_jni.cpp                 # JNI-мост Piper TTS через ONNX Runtime C++ API
│       │   └── vosk_jni.cpp                  # JNI-мост офлайн STT Vosk (fallback на Android STT)
│       ├── java/com/example/
│       │   ├── MainActivity.kt               # Edge-to-edge, фон #090E14, вкладки, SpeechRecognizer, WindowInsets
│       │   ├── nativebridge/
│       │   │   ├── NativeLlamaBridge.kt      # Обёртка над llama.cpp + диагностика загрузки
│       │   │   ├── PiperTtsEngine.kt         # Обёртка Piper ONNX + AudioTrack PCM + парсер .onnx.json
│       │   │   └── VoskSttEngine.kt          # Обёртка Vosk офлайн STT + статус libvosk.so
│       │   ├── data/
│       │   │   ├── AppSettingsRepository.kt  # Настройки, SAF Uri, AGENTS.md, STT/TTS, история с фото
│       │   │   └── MemoryDatabaseHelper.kt   # Локальная SQLite memory.db (facts) + keyword RAG
│       │   ├── model/
│       │   │   └── ShellModels.kt            # TargetBackend, SttEngine, ImageGenBackend, MemoryConflict
│       │   ├── network/
│       │   │   └── LlmNetworkClient.kt       # OkHttp: Termux (чередование ролей), PC Agent, SD/Flux
│       │   ├── storage/
│       │   │   ├── ImageMediaHelper.kt       # Сжатие/Base64 для Vision, PNG и экспорт в MediaStore
│       │   │   └── ModelStorageManager.kt    # SAF OpenDocumentTree (GGUF / .onnx), OkHttp + SHA256
│       │   ├── viewmodel/
│       │   │   └── SovereignViewModel.kt     # Стейт UI, шаблоны Gemma/Llama/ChatML, SQLite RAG, AGENTS.md
│       │   └── ui/
│       │       ├── components/
│       │       │   ├── SmithStyleCore.kt     # Цвет/скорость по состоянию, орбитальные дуги, 3 волны при LISTENING
│       │       │   └── TelemetryStatusStrip.kt # Верхняя полоска: °C, заряд, ОЗУ + бар, CPU/Runtime
│       │       ├── screens/
│       │       │   ├── ChatScreen.kt         # Консоль, Vision, Generate, просмотр и сохранение фото
│       │       │   ├── ModelsScreen.kt       # JNI Engine, SAF GGUF, бейджи mmproj, SHA256
│       │       │   ├── SettingsScreen.kt     # Piper ONNX, Vosk STT, AGENTS.md, System Prompt, :8765/:8000, SD/Flux
│       │       │   └── MemoryScreen.kt       # SQLite memory.db (RAG) + синхронизация с ПК
│       │       └── theme/                    # Color.kt, Theme.kt, Type.kt (Space Grotesk + JetBrains Mono)
│       └── res/                              # Адаптивная иконка, шрифты, strings.xml
└── README.md
```

---

## Быстрый старт

### 1. PC Bridge (`0.0.0.0:8765`)
```bash
pip install fastapi uvicorn requests
python docs/pc_bridge_example.py
```
Доступные эндпоинты: `POST /api/v1/command`, `GET /api/v1/memory`, `POST /api/v1/memory/sync`, `POST /api/v1/vision`, `POST /api/v1/generate`.

### 2. Termux (`llama-server`)
Для текста:
```bash
llama-server -m <model.gguf> --host 127.0.0.1 --port 8080
```
Для режима **Vision** (анализ фото):
```bash
llama-server -m <model.gguf> --mmproj <mmproj.gguf> --host 127.0.0.1 --port 8080
```

### 3. Локальная сборка и тесты
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest --tests com.example.ExampleUnitTest
```

### 4. Сборка в GitHub Actions
Используйте актуальный `.github/workflows/android-build.yml` из репозитория — артефакт APK публикуется под именем `sovereign-shell-v5.0-debug-apk`.

---

## Частые проблемы

| Симптом | Решение |
|---|---|
| `Failed to find package 'tools'` в GitHub Actions | Удалите шаг `android-actions/setup-android@v3` и возьмите актуальный `.github/workflows/android-build.yml` с прямым вызовом `sdkmanager` |
| `validateSigningDebug: debug.keystore not found` | Убедитесь, что в workflow есть шаг `Generate debug.keystore if missing` |
| `Jinja Exception: Conversation roles must alternate` | Обновитесь до v5.0 — история автоматически чередует `user/assistant` |
| Долгая генерация в `LOCAL JNI` | В v5.0 включены `-O3 -DNDEBUG`, автошаблон Gemma/Llama/ChatML, `use_direct_io=false` и таймаут 90 с |
| Vosk показывает `JNI READY (FALLBACK)` | Без `libvosk.so` приложение автоматически использует Android STT |
