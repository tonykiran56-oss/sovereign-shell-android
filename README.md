# Sovereign Shell v3.0 (mini-jarvis-android)

Android-клиент в стиле кибер-терминала (Jetpack Compose + Material 3) с тремя режимами работы:
- **LOCAL JNI** — встроенный нативный движок `libsovereign_llama.so` (NDK + CMake + JNI-мост к `llama.cpp`) для запуска GGUF прямо внутри APK;
- **TERMUX** — OpenAI-совместимый локальный HTTP-сервер (`http://127.0.0.1:8080/v1/chat/completions`);
- **PC AGENT** — удалённое выполнение команд на ПК (`http://<pcHost>/api/v1/command`).

---

## Структура проекта

```text
.
├── .github/workflows/
│   └── android-build.yml                     # CI: установка NDK/CMake, клон llama.cpp, генерация debug.keystore и сборка APK
├── app/
│   ├── build.gradle.kts                      # v3.0 (versionCode=3), NDK ABI (arm64-v8a, x86_64), externalNativeBuild CMake
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml           # Разрешения (INTERNET, RECORD_AUDIO), usesCleartextTraffic, adjustResize
│           ├── cpp/
│           │   ├── CMakeLists.txt            # Сборка libsovereign_llama.so (+ автолинковка third_party/llama.cpp при наличии)
│           │   └── sovereign_llama_jni.cpp   # C++ JNI-мост: загрузка GGUF, токенизация, стриминг токенов, отмена
│           ├── java/com/example/
│           │   ├── MainActivity.kt           # Точка входа, edge-to-edge, вкладки, SpeechRecognizer, WindowInsets (IME)
│           │   ├── nativebridge/
│           │   │   └── NativeLlamaBridge.kt  # Kotlin-обёртка над JNI, проверка возможностей, копирование SAF GGUF для mmap
│           │   ├── data/
│           │   │   └── AppSettingsRepository.kt  # Настройки, SAF Uri, история чата, Memory и SHA256 в SharedPreferences
│           │   ├── model/
│           │   │   └── ShellModels.kt            # Модели данных: вкладки, TargetBackend (LOCAL_JNI/TERMUX/PC_AGENT), GGUF
│           │   ├── network/
│           │   │   └── LlmNetworkClient.kt       # OkHttp-клиент для Termux OpenAI API и PC Agent (/api/v1/command)
│           │   ├── storage/
│           │   │   └── ModelStorageManager.kt    # SAF OpenDocumentTree, скачивание GGUF через OkHttp, проверка SHA256
│           │   ├── viewmodel/
│           │   │   └── SovereignViewModel.kt     # Состояние UI, JNI/HTTP диспетчер, стриминг токенов, TTS
│           │   └── ui/
│           │       ├── components/
│           │       │   └── OrbitalCore.kt        # Анимированное голографическое ядро (Canvas)
│           │       ├── screens/
│           │       │   ├── ChatScreen.kt         # Консоль чата, режимы, кнопка Stop для JNI, IME-фикс, Mic/TTS
│           │       │   ├── ModelsScreen.kt       # Статус JNI Engine, SAF-папка, кнопка «В JNI», скачивание + SHA256
│           │       │   ├── SettingsScreen.kt     # Выбор LOCAL JNI / TERMUX / PC AGENT, хосты, тест соединения
│           │       │   └── MemoryScreen.kt       # Сохранённые заметки и закреплённые ответы ассистента
│           │       └── theme/                    # Color.kt, Theme.kt, Type.kt (Space Grotesk + JetBrains Mono)
│           └── res/                              # Адаптивная иконка, локальные .ttf шрифты, strings.xml
└── README.md
```

---

## Подключение исходников `llama.cpp` для локальной сборки с NDK

В `app/src/main/cpp/CMakeLists.txt` настроена автоматическая проверка `app/src/main/cpp/third_party/llama.cpp/CMakeLists.txt`:
- **В GitHub Actions** workflow `.github/workflows/android-build.yml` автоматически выполняет `git clone --depth 1 https://github.com/ggml-org/llama.cpp.git app/src/main/cpp/third_party/llama.cpp` перед запуском `gradle assembleDebug`, поэтому APK из CI сразу содержит полный инференс `llama.cpp`.
- **Локально** можно выполнить:
  ```bash
  git clone --depth 1 https://github.com/ggml-org/llama.cpp.git app/src/main/cpp/third_party/llama.cpp
  ./gradlew :app:assembleDebug
  ```
- Если папка `third_party/llama.cpp` отсутствует, `libsovereign_llama.so` всё равно компилируется как рабочий JNI-мост без ошибок сборки, а `TERMUX` и `PC AGENT` продолжают работать по HTTP.

---

## Сборка и тесты

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest --tests com.example.ExampleUnitTest
```
