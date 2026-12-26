# Лицензии сторонних компонентов и моделей (Third-Party Licenses)

Настоящий документ перечисляет сторонние библиотеки, нативные компоненты, шрифты и загружаемые AI-модели, используемые или поддерживаемые в **Sovereign Shell v11.5** (`com.sovereignshell.app`, `versionName = "11.5.0"`).

> **Важно:** Сторонние компоненты и модели **имеют собственные лицензии** и не перелицензируются лицензией Sovereign Shell. Перед распространением сборок, модификаций или использованием моделей в коммерческих целях проверьте актуальные условия на официальных страницах соответствующих проектов.

---

## 1. Нативные C/C++ компоненты (JNI)

Подключаются при сборке APK через `app/src/main/cpp/CMakeLists.txt` и workflow `.github/workflows/android-build.yml`.

| Компонент | Версия / источник | Лицензия | Назначение |
| --- | --- | --- | --- |
| **llama.cpp** | [`ggml-org/llama.cpp`](https://github.com/ggml-org/llama.cpp) (`git clone --depth 1`) | **MIT License** | Локальный инференс GGUF-моделей (`libsovereign_llama.so`) |
| **Vosk API / Vosk Android** | [`alphacep/vosk-api`](https://github.com/alphacep/vosk-api) / `com.alphacephei:vosk-android` (`0.3.75`, резерв `0.3.47`) | **Apache License 2.0** | Офлайн-распознавание речи STT (`libvosk.so`, `libsovereign_vosk.so`) |

> Примечание: версии `llama.cpp` не зафиксированы (сборка берёт свежий код). Без исходников `llama.cpp` / `libvosk.so` нативные мосты собираются в режиме заглушки.

---

## 2. Активные runtime-зависимости (Android / Kotlin)

Список соответствует активным `implementation(...)` зависимостям в `app/build.gradle.kts` и версиям в `gradle/libs.versions.toml`.

| Библиотека | Версия | Лицензия | Источник |
| --- | --- | --- | --- |
| **AndroidX Activity Compose** | `1.10.1` | Apache License 2.0 | `androidx.activity:activity-compose` |
| **AndroidX Core KTX** | `1.18.0` | Apache License 2.0 | `androidx.core:core-ktx` |
| **AndroidX DataStore Preferences** | `1.1.7` | Apache License 2.0 | `androidx.datastore:datastore-preferences` |
| **AndroidX Lifecycle** (`runtime-ktx`, `runtime-compose`, `viewmodel-compose`) | `2.8.7` | Apache License 2.0 | `androidx.lifecycle:*` |
| **AndroidX WorkManager** (`work-runtime-ktx`) | `2.10.0` | Apache License 2.0 | `androidx.work:work-runtime-ktx` |
| **Jetpack Compose BOM** (`ui`, `ui-graphics`, `ui-tooling-preview`, `material3`, `material-icons-core`, `material-icons-extended`) | `2024.09.00` | Apache License 2.0 | `androidx.compose:*` |
| **Kotlinx Coroutines** (`core`, `android`) | `1.10.2` | Apache License 2.0 | `org.jetbrains.kotlinx:kotlinx-coroutines-*` |
| **Square OkHttp** | `4.10.0` | Apache License 2.0 | `com.squareup.okhttp3:okhttp` |
| **Square OkHttp Logging Interceptor** | `4.10.0` | Apache License 2.0 | `com.squareup.okhttp3:logging-interceptor` |
| **Firebase BOM** *(объявлен как `platform`, сами Firebase-модули сейчас закомментированы и не используются)* | `35.1.0` | Apache License 2.0 | `com.google.firebase:firebase-bom` |

Системные API Android (`TextToSpeech`, `SpeechRecognizer`, `SQLite` и другие) предоставляются самим устройством и в APK не входят.

OkHttp использует библиотеку **Okio** (Apache License 2.0).

---

## 3. Плагины сборки и инструменты

| Инструмент / плагин | Версия | Лицензия |
| --- | --- | --- |
| **Android Gradle Plugin (AGP)** | `9.1.1` | Apache License 2.0 |
| **Kotlin / Compose Compiler Plugin** | `2.4.21` | Apache License 2.0 |
| **KSP (Kotlin Symbol Processing)** | `2.3.14` | Apache License 2.0 |
| **Secrets Gradle Plugin** | `2.0.1` | Apache License 2.0 |
| **Google Services Gradle Plugin** | `4.5.0` | Apache License 2.0 |
| **Android NDK / CMake** (CI-сборка) | NDK `27.0.12077973`, CMake `3.22.1` | Android SDK License / BSD-3-Clause (CMake) |

---

## 4. Зависимости только для тестирования

Не включаются в релизный APK.

| Библиотека | Версия | Лицензия |
| --- | --- | --- |
| **JUnit 4** | `4.13.2` | **Eclipse Public License 1.0 (EPL-1.0)** |
| **Robolectric** | `4.16.1` | **MIT License** |
| **AndroidX Test** (`core 1.6.1`, `ext:junit 1.3.0`, `runner 1.6.2`, `espresso-core 3.7.0`) | см. `gradle/libs.versions.toml` | Apache License 2.0 |
| **Compose UI Test** (`ui-test-junit4`, `ui-test-manifest`, `ui-tooling`) | из BOM `2024.09.00` | Apache License 2.0 |
| **Kotlinx Coroutines Test** | `1.10.2` | Apache License 2.0 |

> Примечание: закомментированные зависимости в `app/build.gradle.kts` (`accompanist-permissions`, `camera-*`, `navigation-compose`, `room-*`, `coil-compose`, `moshi-*`, `retrofit`, `play-services-location`, `firebase-ai`, `firebase-firestore`, `firebase-auth`, `credentials*`, `googleid`, `firebase-appcheck-*`) **не входят** в текущую сборку APK.

---

## 5. Встроенные шрифты и медиаресурсы

| Ресурс | Расположение | Лицензия |
| --- | --- | --- |
| **Space Grotesk** | `app/src/main/res/font/space_grotesk.ttf` | **SIL Open Font License 1.1 (OFL-1.1)** |
| **JetBrains Mono** | `app/src/main/res/font/jetbrains_mono.ttf` | **SIL Open Font License 1.1 (OFL-1.1)** |
| **SFX-звуки (17 WAV-файлов, ~300 КБ)** | `app/src/main/assets/sfx/*.wav` | Ресурсы проекта, Apache-2.0 (синтезированы скриптом `gen_sfx.py`) |

---

## 6. Загружаемые AI-модели (не входят в APK)

Ни одна LLM- или STT-модель **не встраивается** в APK. Модели скачиваются пользователем отдельно по его инициативе и регулируются лицензиями своих авторов и репозиториев.

### 6.1. Каталог GGUF-моделей (`AppSettingsRepository.DEFAULT_MODELS`)

| Модель | Квант | Репозиторий (Hugging Face) | Лицензия / условия |
| --- | --- | --- | --- |
| **Qwen 2.5 0.5B Instruct** | `Q4_K_M` | [`Qwen/Qwen2.5-0.5B-Instruct-GGUF`](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) | **Apache-2.0** |
| **Gemma 3 1B Instruct** | `Q4_K_M` | [`unsloth/gemma-3-1b-it-GGUF`](https://huggingface.co/unsloth/gemma-3-1b-it-GGUF) | **Gemma Terms of Use** |
| **Qwen 2.5 1.5B Instruct** | `Q4_K_M` | [`Qwen/Qwen2.5-1.5B-Instruct-GGUF`](https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF) | **Apache-2.0** |
| **Gemma 2 2B Instruct** | `Q4_K_M` | [`bartowski/gemma-2-2b-it-GGUF`](https://huggingface.co/bartowski/gemma-2-2b-it-GGUF) | **Gemma Terms of Use** |
| **Qwen 3 1.7B** | `Q8_0` | [`Qwen/Qwen3-1.7B-GGUF`](https://huggingface.co/Qwen/Qwen3-1.7B-GGUF) | **Apache-2.0** |
| **Qwen 2.5 3B Instruct** | `Q4_K_M` | [`Qwen/Qwen2.5-3B-Instruct-GGUF`](https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF) | **Qwen Research License** (перед коммерческим использованием прочитайте условия) |
| **Qwen 3 4B** | `Q4_K_M` | [`Qwen/Qwen3-4B-GGUF`](https://huggingface.co/Qwen/Qwen3-4B-GGUF) | **Apache-2.0** |
| **Gemma 3 4B Instruct** | `Q4_K_M` | [`unsloth/gemma-3-4b-it-GGUF`](https://huggingface.co/unsloth/gemma-3-4b-it-GGUF) | **Gemma Terms of Use** |

> Примечание: квантованные сборки от сторонних авторов (например, `unsloth`, `bartowski`) могут сопровождаться дополнительными замечаниями на странице репозитория; базовые веса моделей Gemma регулируются [Gemma Terms of Use](https://ai.google.dev/gemma/terms).

### 6.2. Офлайн STT-модель (не входит в APK)

| Модель | Источник | Лицензия |
| --- | --- | --- |
| **Vosk Small RU 0.22** (`vosk-model-small-ru-0.22`, ~45 МБ) | [`alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip`](https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip) | **Apache License 2.0** *(уточняйте на странице моделей Vosk)* |

### 6.3. Пользовательские модели и внешние бэкенды

Любые модели, подключённые пользователем самостоятельно (через SAF-папку, пользовательскую ссылку, **TERMUX** `llama-server` или **PC AGENT**), подчиняются исключительно лицензиям соответствующих моделей и программных продуктов.

---

## 7. Тексты лицензий и уведомления об авторских правах

- **Apache License 2.0:** полный текст в файле [LICENSE](LICENSE)
- **SIL Open Font License 1.1:** https://openfontlicense.org/open-font-license-official-text/
- **Eclipse Public License 1.0:** https://www.eclipse.org/legal/epl-v10.html
- **BSD 3-Clause:** https://opensource.org/license/bsd-3-clause
- **Gemma Terms of Use:** https://ai.google.dev/gemma/terms

### Шрифты (OFL-1.1)

- Copyright 2020 The Space Grotesk Project Authors (https://github.com/floriankarsten/space-grotesk)
- Copyright 2020 The JetBrains Mono Project Authors (https://github.com/JetBrains/JetBrainsMono)

### llama.cpp (MIT License)

```
MIT License

Copyright (c) 2023-2026 The ggml authors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
