# Sovereign Shell v4.0 (mini-jarvis-android)

Android-клиент в стиле кибер-терминала (Jetpack Compose + Material 3, тёмный интерфейс `#090E14` с голографическим ядром `SmithStyleCore`) и тремя бэкендами:
- **LOCAL JNI** — встроенный нативный движок `libsovereign_llama.so` (NDK + CMake + JNI-мост к `llama.cpp`) для запуска GGUF внутри APK;
- **TERMUX** — OpenAI-совместимый локальный HTTP-сервер (`http://127.0.0.1:8080/v1/chat/completions`), включая мультимодальный Vision с `--mmproj`;
- **PC AGENT** — удалённое выполнение команд, Vision, генерация изображений и синхронизация памяти (`memory.db`) с ПК.

---

## Структура проекта

```text
.
├── .github/workflows/
│   └── android-build.yml                     # CI: NDK/CMake, клон llama.cpp, ONNX Runtime для Piper, debug.keystore, APK v4.0
├── docs/
│   └── pc_bridge_example.py                  # Эталонный FastAPI-мост для ПК (/command, /memory/sync, /vision, /generate)
├── app/
│   ├── build.gradle.kts                      # v4.0.0 (versionCode=4), NDK ABI (arm64-v8a, x86_64), CMake + jniLibs
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml           # INTERNET, RECORD_AUDIO, usesCleartextTraffic, adjustResize (zero-permission media)
│           ├── cpp/
│           │   ├── CMakeLists.txt            # Сборка libsovereign_llama.so и libsovereign_piper.so
│           │   ├── sovereign_llama_jni.cpp   # C++ JNI-мост llama.cpp (UTF-8 буферизация кириллицы, mmap, lastError, top_k/top_p)
│           │   └── piper_jni.cpp             # C++ JNI-мост для Piper TTS через ONNX Runtime C++ API
│           ├── java/com/example/
│           │   ├── MainActivity.kt           # Точка входа, фон #090E14, вкладки, SpeechRecognizer (RMS), WindowInsets
│           │   ├── nativebridge/
│           │   │   ├── NativeLlamaBridge.kt  # Kotlin JNI-обёртка над llama.cpp + диагностика ошибок загрузки
│           │   │   └── PiperTtsEngine.kt     # Kotlin JNI-обёртка Piper ONNX + AudioTrack PCM + парсер .onnx.json
│           │   ├── data/
│           │   │   └── AppSettingsRepository.kt  # Настройки, SAF Uri, генерация, контекст памяти, история с фото
│           │   ├── model/
│           │   │   └── ShellModels.kt            # Модели данных: TargetBackend, ImageGenBackend, AttachedImage, MemoryConflict
│           │   ├── network/
│           │   │   └── LlmNetworkClient.kt       # OkHttp: Termux LLM/Vision, PC Agent (/command, /vision, /memory/sync), SD/Flux
│           │   ├── storage/
│           │   │   ├── ImageMediaHelper.kt       # Сжатие/Base64 для Vision, сохранение сгенерированных PNG и экспорт в MediaStore
│           │   │   └── ModelStorageManager.kt    # SAF OpenDocumentTree (GGUF и .onnx голоса), OkHttp-загрузка + SHA256
│           │   ├── viewmodel/
│           │   │   └── SovereignViewModel.kt     # Стейт UI, автозагрузка активной GGUF в JNI, контекст Memory, Vision/Generate
│           │   └── ui/
│           │       ├── components/
│           │       │   └── SmithStyleCore.kt     # Лёгкое Canvas-ядро (3 радиальных градиента + 2 гало, без шейдеров)
│           │       ├── screens/
│           │       │   ├── ChatScreen.kt         # Консоль, Vision (Галерея/Камера), Generate (SD/Flux), просмотр и сохранение фото
│           │       │   ├── ModelsScreen.kt       # JNI Engine + ошибки, SAF GGUF, бейджи mmproj, скачивание + SHA256
│           │       │   ├── SettingsScreen.kt     # Piper ONNX, System Prompt + контекст Memory, настройки SD/Flux/PC Agent
│           │       │   └── MemoryScreen.kt       # Память + syncMemory() к ПК (Last-Write-Wins / Ручное подтверждение)
│           │       └── theme/                    # Color.kt (#090E14), Theme.kt, Type.kt (Space Grotesk + JetBrains Mono)
│           └── res/                              # Адаптивная иконка, локальные .ttf шрифты, strings.xml
└── README.md
```

---

## Что нового в v4.0

- **Стабильный LOCAL JNI (`llama.cpp`)**: автозагрузка активной `.gguf`-модели при переключении на `LOCAL JNI`, шаблон Qwen 2.5 ChatML (`<|im_start|>...<|im_end|>`), буферизация многобайтовых UTF-8 символов кириллицы, сэмплинг (`penalties` + `top_k` + `top_p`), `mmap`, вывод `lastError` и выделение файлов `mmproj` в `ModelsScreen` чтобы случайно не загрузить проектор вместо базовой LLM.
- **Память и история в Termux / JNI**: переключатель **«Контекст Memory + история чата»** подмешивает сохранённые факты и последние сообщения диалога в каждый запрос.
- **Режим Vision (анализ фото)**: zero-permission выбор из **Галереи** (`PickVisualMedia`) и съёмка с **Камеры** (`TakePicturePreview`), миниатюра над строкой ввода, сжатие в JPEG Base64 и отправка в OpenAI-совместимый `image_url` (Termux `--mmproj`) или `POST /api/v1/vision` (PC Agent).
- **Режим Generate (генерация изображений)**: реальные HTTP-бэкенды **SD WebUI / A1111** (`/sdapi/v1/txt2img`), **PC Agent** (`/api/v1/generate`) и **OpenAI / Flux** (`/v1/images/generations`), панель выбора размера/шагов/negative prompt, просмотр на весь экран и сохранение в `Pictures/SovereignShell` через `MediaStore`.
- **Совместимость с PC Agent и `sync_to_phone.py`**: парсинг `{"reply": "..."}` в приоритете, fallback `GET /api/v1/memory`, поддержка кортежей `[fact, created_at]` из `memory.db`, плюс эталонный сервер `docs/pc_bridge_example.py`.

---

## Сборка и тесты

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest --tests com.example.ExampleUnitTest
```
