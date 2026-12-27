<div align="center">

# TG WS Proxy для Android

**Локальный прокси для Telegram прямо на телефоне.**
Без своего сервера: включил, нажал «Добавить в Telegram» и пользуешься.

[Скачать APK](../../releases/latest) · [Быстрый старт](#быстрый-старт) · [Если не работает](#если-не-работает)

<img src="docs/images/home-off.png" width="31%" alt="Прокси выключен">&nbsp;
<img src="docs/images/home-starting.png" width="31%" alt="Запуск прокси">&nbsp;
<img src="docs/images/home-on.png" width="31%" alt="Прокси работает">

</div>

## Как это работает

Приложение запускает MTProto-прокси по адресу `127.0.0.1:1443`, а Telegram подключается к нему как к обычному прокси.
До серверов Telegram трафик идёт через WebSocket. Если прямой путь закрыт, пробуются запасные:
Cloudflare Worker, Cloudflare и TCP.

Это Android-порт [Flowseal/tg-ws-proxy](https://github.com/Flowseal/tg-ws-proxy): ядро переписано на Rust,
интерфейс сделан на Jetpack Compose.

## Возможности

- **Запуск одной кнопкой**, скорость, маршрут и статистика прошлого сеанса.
- **Встроенный WARP** (AmneziaWG) с несколькими конфигами и выбором приложений для туннеля.
- **Виджет** на рабочий стол, чтобы включать и выключать WARP.
- **Проверка связи** и счётчик трафика.
- **Темы:** стекло, GTA, AMOLED и светлая.
- **Экономия батареи**, автозапуск и обновления из самого приложения.

## Быстрый старт

1. Скачайте APK из [Releases](../../releases/latest) и установите. Нужен Android 7.0 или новее и процессор arm64.
2. Нажмите кнопку питания на главном экране.
3. Нажмите **«Добавить в Telegram»** и подтвердите.
4. Отключите оптимизацию батареи для приложения, чтобы Android не останавливал прокси.

## Если не работает

Часто так бывает на мобильном интернете. Откройте **«Проверка связи»** на вкладке WARP, она покажет, какие пути живы.

**WARP (проще всего).** Возьмите бесплатный конфиг AmneziaWG на
[warp-generation.github.io](https://warp-generation.github.io/) (для мобильной сети серверы `[LTE]`),
загрузите его на вкладке **WARP** и включите переключатель. Туннель работает, пока запущен прокси.
По умолчанию в него идут Telegram и само приложение, список можно изменить.
Если включён другой VPN, WARP ждёт его выключения.

**Свой Cloudflare Worker.** Укажите домен в **Настройки → Расширенные**.
Как создать Worker, описано у [Flowseal/tg-ws-proxy](https://github.com/Flowseal/tg-ws-proxy).

**Не грузятся фото и видео без Premium.** В **Настройки → Расширенные → IP дата-центров** оставьте только строку с `4:`.

Если ничего не помогло, откройте меню **⋯** и нажмите **«Отправить отчёт»**: secret в нём скрыт.

## Для разработчиков

<details>
<summary><b>Сборка APK</b></summary>

Нужны JDK 17, Android SDK, NDK 26, Rust и `cargo-ndk`.

```bash
rustup target add aarch64-linux-android
cargo install cargo-ndk
cd android
./gradlew assembleDebug
```

Можно собрать и на GitHub: **Actions → Build Android APK → Run workflow**.
Версия имеет вид `<версия ядра>.<ревизия>`, например `1.12.0.3`.

</details>

<details>
<summary><b>Ядро и консольная версия</b></summary>

Ядро лежит в [`rust-core/`](rust-core) и подключается через JNI. Оно умеет пул соединений, Fake-TLS,
HTTP/2-линию для медиа и автозагрузку доменов Cloudflare. На компьютере (Windows, Linux, macOS)
его можно запустить как программу:

```bash
cd rust-core
cargo run --release --bin tgws -- --port 1443
```

На Windows есть `tgws.bat`. Все опции: `tgws --help`.

</details>

<details>
<summary><b>Тесты</b></summary>

```bash
cd rust-core
cargo test
```

`tests/golden.rs` сверяет ядро с оригинальной реализацией на Python. Пересоздать эталоны:

```bash
PYTHONPATH=/path/to/tg-ws-proxy python3 scripts/gen_golden.py
```

</details>

## Безопасность и лицензия

Релизные APK подписаны одним ключом, его отпечаток указан в [SECURITY.md](SECURITY.md).
Лицензия [MIT](LICENSE). Идея и исходное ядро: [Flowseal/tg-ws-proxy](https://github.com/Flowseal/tg-ws-proxy).
