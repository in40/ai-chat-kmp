# ai-chat-kmp — порт боевого AI Chat на Kotlin Multiplatform

Одна кодовая база (`shared/`) собирает Android и iOS. Android-таргет собирается
на Linux; iOS — только на macOS (Xcode), см. `iosApp/README.md`.

## Модули
- `shared/` — общий код: `net/` (Ktor: OpenAI-SSE, Langflow, STT), `tools/`
  (MCP-поиск, EPA-диспетчер), `epa/` (EpaClient + MamBridge expect/actual),
  `tts/` `stt/` (sherpa-onnx JNI / AudioRecord), `chat/` (сессии, tool-цикл,
  слоты), `settings/` (EncryptedSharedPreferences / Keychain), `ui/` (Compose
  Multiplatform: тема VTB, пилюля-композер, орбы, markdown).
- `androidApp/` — Android-точка входа.
- `iosApp/` — инструкция Xcode-шелла (создаётся на Mac).

## Сборка Android (Linux)
```bash
scripts/sync_tts_assets.sh /path/to/ai-chat-android   # sherpa .so + piper v5 (не в git)
export ANDROID_HOME=/path/to/sdk
./gradlew :androidApp:assembleDebug                    # демо-id com.in40.aichat.kmp
./gradlew :androidApp:assembleDebug -PcontainerId=true # контейнерный id com.in40.aichat (MAM/WorksPad)
```
APK: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

## Варианты id
- демо (`com.in40.aichat.kmp`) — ставится рядом с боевым приложением, MAM недоступен;
- контейнерный (`com.in40.aichat`) — для работы EPA через тоннель WorksPad; требует
  установки в управляемый профиль и заменяет боевое приложение.

## Что портировано
Чат со стримингом и markdown; несколько диалогов (drawer, глобальный поиск);
история в SQLDelight; system-промпт; инструменты (интернет-поиск MCP, дата,
EPA-карточка/поиск — через MAM-туннель); режимы Модель/ИФТ-flow на сообщение;
STT (микрофон→WAV→whisper) и офлайн-TTS (Piper irina/dmitri, потоковая озвучка,
голос/темп); 👍/👎 + статистика; сценарии-шаблоны со слотами {slx}/{клиент}/
{компания}/{ИНН}/{дата} (regex + LLM-экстракция); экспорт переписки; тема VTB
(light/dark), орбы, сплэш/иконка леопард.

## Не портировано (осознанно)
- iOS-реализации sherpa-onnx (нужен .xcframework, собирается на Mac) и
  AVAudioEngine-запись — API общий, заглушки `available=false`;
- MAM-мост на iOS — ждём SDK/ответ вендора WorksPad;
- режимы прокрутки 1/3/4 (в бою 4 режима; здесь — «вопрос к верху»);
- ИФТ-STT через Langflow flow (bench-эндпоинт портирован).

## CI-контур (внутренний)
Сборка: .108 (`/root/builds/aichat-kmp`), раздача: .215:3080
`/artifacts/task-aichat-kmp/` (демо) и `/artifacts/task-aichat-kmp-mam/`.
