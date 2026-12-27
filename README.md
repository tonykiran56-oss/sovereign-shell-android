# Sovereign Shell для Android

<p align="center">
  <img src="screenshots/1.jpg" width="210" alt="Sovereign Shell screenshot 1">
  <img src="screenshots/2.jpg" width="210" alt="Sovereign Shell screenshot 2">
  <img src="screenshots/3.jpg" width="210" alt="Sovereign Shell screenshot 3">
  <img src="screenshots/4.jpg" width="210" alt="Sovereign Shell screenshot 4">
  <img src="screenshots/5.jpg" width="210" alt="Sovereign Shell screenshot 5">
  <img src="screenshots/6.jpg" width="210" alt="Sovereign Shell screenshot 6">
  <img src="screenshots/7.jpg" width="210" alt="Sovereign Shell screenshot 7">
</p>



Локальный AI-ассистент на смартфоне: GGUF-модели работают прямо на устройстве через `llama.cpp`.
Может подключаться к вашему ПК с Sovereign Shell для Windows.

## Возможности

- **Чат с локальной моделью** (LOCAL JNI). Интернет нужен только для скачивания модели
- **Три режима:** на телефоне, через сервер в Termux, через ваш ПК (PC Agent)
- **Память** на устройстве с поиском. Черновики `STAGING` попадают в ответы и на ПК только после вашего подтверждения
- **Голос:** распознавание (Vosk офлайн или Android STT) и озвучка системным синтезатором
- **Быстрые действия без модели:** фонарик, таймер, будильник, заметки, громкость
- **Анализ фото** через Termux или ПК

## Требования

- Android 7.0 или новее, процессор arm64
- Свободная память под модель. Приложение подскажет подходящую по объёму ОЗУ

## Установка

1. Скачайте APK на странице [Releases](../../releases). Для обычного использования берите последнюю версию без пометки Pre-release
2. Разрешите установку из этого источника
3. На вкладке **Models** скачайте модель и нажмите загрузку

## Что важно знать о сети и данных

- Связь с ПК и Termux идёт по HTTP без шифрования. Используйте только домашнюю сеть или Tailscale
- Android STT и системный синтезатор зависят от настроек телефона и могут обращаться к сети. Для офлайн-распознавания выберите Vosk
- Токен PC Agent хранится в Android Keystore
- Скорость ответа зависит от модели и телефона. Локальная генерация идёт на процессоре

## Статус
**Beta.** Проект развивается одним автором, возможны ошибки. Версии с пометкой Pre-release экспериментальные. Ошибки и предложения пишите в [Issues](../../issues).

## Сборка

GitHub Actions собирает APK по файлу `.github/workflows/android-build.yml`.
Тесты: `./gradlew :app:testDebugUnitTest`

## Поддержать проект

Если Sovereign Shell оказался полезным, вы можете поддержать разработку переводом в **TON** или **USDT (сеть TON)**:

```text
UQA4nDcmshBgzv-wAUvqLz7OGmbenvJ2BYdcVUHQC_1_Bad6
```
## Лицензия

Код проекта распространяется по лицензии Apache-2.0, см. [LICENSE](LICENSE).
Сторонние компоненты и модели имеют собственные лицензии: llama.cpp (MIT), Vosk (Apache-2.0),
шрифты JetBrains Mono и Space Grotesk (OFL). Лицензия каждой модели указана в каталоге перед скачиванием.
