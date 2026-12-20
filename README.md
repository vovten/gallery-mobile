# Галерея — мобильный клиент (Android)

Телефонная версия клиента галереи. Отдельный проект, отдельный репозиторий.
Код галереи и ТВ-приложения не затрагивается.

## Что умеет

- **Фото** — лента с бесконечной прокруткой (по 60, сетка 3 колонки на телефоне),
  сортировки: новые / старые / по имени / по размеру, фильтр по папке или году.
- **Просмотр** — полноэкранный, свайп влево/вправо между фото, зум двумя пальцами 1–5x,
  панорамирование, тап скрывает инфо-панель (название, дата, разрешение, размер, лица).
- **Поиск** — смысловой поиск сервера. Голосовой ввод через системный распознаватель
  (`RecognizerIntent`, ru-RU) или обычный текст. Бейдж score в углу плитки.
- **Альбомы** — сетка папок с обложками + быстрый фильтр по годам.
- **Настройки** — адрес сервера, логин, пароль, включение голоса, «Проверить связь».

## Адрес сервера

По умолчанию `http://192.168.1.10:8091/` (дома, локальная сеть).
Снаружи — `https://gallery.example.com/`. Меняется в настройках, в коде не зашит.

## Авторизация

`POST /api/login` → `Bearer`-токен, живёт 30 дней. Токен сохраняется между запусками
(SharedPreferences + срок годности), при 401 сбрасывается и логин повторяется.
Пароль меняется в настройках.

## Сборка

```bash
export JAVA_HOME=/home/node/tools/jdk
export ANDROID_HOME=/home/node/tools/sdk
export PATH=$JAVA_HOME/bin:/home/node/tools/gradle-8.7/bin:$PATH
gradle assembleDebug --no-daemon --console=plain --max-workers=1
```
APK: `app/build/outputs/apk/debug/app-debug.apk`

Контейнеру выделено 2 ГБ памяти, поэтому в `gradle.properties`:
`-Xmx900m`, `kotlin.compiler.execution.strategy=in-process`, `workers.max=1`,
`parallel=false`, `daemon=false`. Меньше — не трогать.

## Установка

```bash
adb install -r app-debug.apk
```

или скинуть APK на телефон и открыть. Нужен Android 5.0+ (minSdk 21), targetSdk 34.

## Структура

```
app/src/main/java/ru/volk/gallerymobile/
├── MainActivity.kt
├── data/          Models, GalleryApi, ApiFactory, GalleryRepository, Settings
└── ui/            Theme, AppRoot, ViewerScreen, SearchTab, SettingsScreen, GalleryViewModel
```

Слой `data` — тот же, что в ТВ-версии (общий контракт API), отличается только UI.

## Что дальше

- Оффлайн-кэш обложек и последней ленты
- Pinch-to-zoom с инерцией и двойным тапом
- Логин-экран вместо тихого логина гостём
- Загрузка/сохранение фото в галерею телефона
