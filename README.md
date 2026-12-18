# Sovereign Shell v3.0 (mini-jarvis-android)

Android-клиент в стиле кибер-терминала (Jetpack Compose + Material 3, тёмный интерфейс `#090E14` с голографическим ядром `SmithStyleCore`) и тремя бэкендами:
- **LOCAL JNI** — встроенный нативный движок `libsovereign_llama.so` (NDK + CMake + JNI-мост к `llama.cpp`) для запуска GGUF внутри APK;
- **TERMUX** — OpenAI-совместимый локальный HTTP-сервер (`http://127.0.0.1:8080/v1/chat/completions`);
- **PC AGENT** — удалённое выполнение команд и синхронизация памяти с ПК (`http://<pcHost>/api/v1/command`, `/api/v1/memory/sync`).

---

## Структура проекта

```text
.
├── .github/workflows/
│   └── android-build.yml                     # CI: NDK/CMake, клон llama.cpp, ONNX Runtime для Piper, debug.keystore, APK
├── app/
│   ├── build.gradle.kts                      # v3.0 (versionCode=3), NDK ABI (arm64-v8a, x86_64), CMake + jniLibs
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml           # Разрешения (INTERNET, RECORD_AUDIO), usesCleartextTraffic, adjustResize
│           ├── cpp/
│           │   ├── CMakeLists.txt            # Сборка libsovereign_llama.so и libsovereign_piper.so
│           │   ├── sovereign_llama_jni.cpp   # C++ JNI-мост для llama.cpp (GGUF, токенизация, стриминг)
│           │   └── piper_jni.cpp             # C++ JNI-мост для Piper TTS через ONNX Runtime C++ API
│           ├── java/com/example/
│           │   ├── MainActivity.kt           # Точка входа, фон #090E14, вкладки, SpeechRecognizer (RMS), WindowInsets
│           │   ├── nativebridge/
│           │   │   ├── NativeLlamaBridge.kt  # Kotlin JNI-обёртка над llama.cpp + стейджинг SAF GGUF
│           │   │   └── PiperTtsEngine.kt     # Kotlin JNI-обёртка Piper ONNX + AudioTrack PCM + парсер .onnx.json
│           │   ├── data/
│           │   │   └── AppSettingsRepository.kt  # Настройки, SAF Uri (модели + голос), пресеты промптов, Memory
│           │   ├── model/
│           │   │   └── ShellModels.kt            # Модели данных: бэкенды, Piper Voice, MemoryConflict, SystemPromptPreset
│           │   ├── network/
│           │   │   └── LlmNetworkClient.kt       # OkHttp: Termux LLM, PC Agent команды и syncMemory (/api/v1/memory/sync)
│           │   ├── storage/
│           │   │   └── ModelStorageManager.kt    # SAF OpenDocumentTree (GGUF и .onnx голоса), OkHttp-загрузка + SHA256
│           │   ├── viewmodel/
│           │   │   └── SovereignViewModel.kt     # Стейт UI, JNI/HTTP диспетчер, Piper/TTS, syncMemory + конфликты
│           │   └── ui/
│           │       ├── components/
│           │       │   └── SmithStyleCore.kt     # Сверхлёгкое Canvas-ядро (3 радиальных градиента + 2 гало, без шейдеров)
│           │       ├── screens/
│           │       │   ├── ChatScreen.kt         # Консоль (расширяемая), меню System Prompt, IME-фикс, Mic/TTS
│           │       │   ├── ModelsScreen.kt       # Статус JNI Engine, SAF-папка GGUF, кнопка «В JNI», скачивание + SHA256
│           │       │   ├── SettingsScreen.kt     # Настройки «Голос» (Piper ONNX + папка SAF), System Prompt, бэкенды
│           │       │   └── MemoryScreen.kt       # Память + syncMemory() к ПК (Last-Write-Wins / Ручное подтверждение)
│           │       └── theme/                    # Color.kt (#090E14), Theme.kt, Type.kt (Space Grotesk + JetBrains Mono)
│           └── res/                              # Адаптивная иконка, локальные .ttf шрифты, strings.xml
└── README.md
```

---

## Что добавлено

- **Piper «внутри APK» (`libsovereign_piper.so` + `PiperTtsEngine`)**: JNI-мост поверх ONNX Runtime C++ API, загрузка `.onnx` и `.onnx.json` из выбранной через SAF папки с голосами, воспроизведение PCM через `AudioTrack`, настройка скорости/тона и резервный откат на Android TTS.
- **Меню System Prompt**: быстрый чип в шапке чата и секция в `Settings` с пресетами (`Sovereign Default`, `Code Architect`, `Termux / Linux Ops`, `Краткий режим`) и созданием собственных промптов.
- **Синхронизация `syncMemory()`**: кнопка **«Синхр.»** в `MemoryScreen` отправляет локальные записи по `OkHttp` на `POST http://<pcHost>/api/v1/memory/sync`, сливает факты по `id`/`timestamp` и поддерживает режимы **Last-Write-Wins** и **Ручное подтверждение** конфликтов.
- **Расширяемый чат и `SmithStyleCore`**: кнопка разворачивания окна чата на весь экран, фон `#090E14` и лёгкое пульсирующее ядро `SmithStyleCore` на кэшированных `Brush.radialGradient` с противофазным откликом на речь.

---

## Сборка и тесты

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest --tests com.example.ExampleUnitTest
```
