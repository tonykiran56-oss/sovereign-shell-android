.
├── app/
│   ├── build.gradle.kts                      # Конфигурация модуля, applicationId, зависимости (OkHttp, Compose)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml           # Разрешения (INTERNET, RECORD_AUDIO), usesCleartextTraffic, adjustResize
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt           # Точка входа, edge-to-edge, вкладки, SpeechRecognizer, WindowInsets (IME)
│       │   │   ├── data/
│       │   │   │   └── AppSettingsRepository.kt  # Хранение настроек, SAF Uri, истории чата, Memory и SHA256 в SharedPreferences
│       │   │   ├── model/
│       │   │   │   └── ShellModels.kt            # Модели данных: вкладки, бэкенды, сообщения, GGUF-модели, прогресс
│       │   │   ├── network/
│       │   │   │   └── LlmNetworkClient.kt       # OkHttp-клиент для Termux OpenAI API и PC Agent (/api/v1/command)
│       │   │   ├── storage/
│       │   │   │   └── ModelStorageManager.kt    # SAF OpenDocumentTree, скачивание GGUF через OkHttp, проверка SHA256
│       │   │   ├── viewmodel/
│       │   │   │   └── SovereignViewModel.kt     # Состояние UI, отправка команд, загрузка моделей, TTS
│       │   │   └── ui/
│       │   │       ├── components/
│       │   │       │   └── OrbitalCore.kt        # Анимированное голографическое ядро (Canvas)
│       │   │       ├── screens/
│       │   │       │   ├── ChatScreen.kt         # Консоль чата, режимы (Chat/Vision/Code/Generate), ввод + IME-фикс, Mic/TTS
│       │   │       │   ├── ModelsScreen.kt       # Выбор SAF-папки, список локальных GGUF, скачивание + SHA256
│       │   │       │   ├── SettingsScreen.kt     # Выбор Target (TERMUX / PC AGENT), хосты, Bearer token, тест связи
│       │   │       │   └── MemoryScreen.kt       # Сохранённые заметки и закреплённые ответы ассистента
│       │   │       └── theme/
│       │   │           ├── Color.kt              # Палитра (Obsidian, CyanElectric, GoldAmber)
│       │   │           ├── Theme.kt              # SovereignShellTheme
│       │   │           └── Type.kt               # Шрифты Space Grotesk и JetBrains Mono
│       │   └── res/
│       │       ├── font/                     # Локальные .ttf шрифты (jetbrains_mono, space_grotesk)
│       │       ├── drawable/                 # Адаптивный foreground/background и графика иконки
│       │       ├── mipmap-*/                 # Иконки приложения для всех плотностей экрана
│       │       └── values/strings.xml        # Строковые ресурсы интерфейса
│       └── test/java/com/example/
│           ├── ExampleUnitTest.kt            # Unit-тесты (нормализация URL для PC Agent)
│           └── ExampleRobolectricTest.kt     # Robolectric UI/репозиторий тесты
├── gradle/libs.versions.toml                 # Каталог версий библиотек
├── settings.gradle.kts                       # Настройка Gradle-проекта
└── README.md                                 # Документация и структура проекта