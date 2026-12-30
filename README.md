# Solo Leveling Cinema для TLauncher · Windows x64

**[Скачать SoloLeveling.zip](https://github.com/jiggerman/Sololeveling/releases/download/v1.1.0-tl.3/SoloLeveling.zip)** · [Все выпуски](https://github.com/jiggerman/Sololeveling/releases)

1. Закройте игру и TLauncher. Распакуйте **SoloLeveling.zip** в отдельную папку.
2. Запустите **Install.cmd** и дождитесь сообщения **Installed SoloLeveling-Cinema-1.1.0**. Для установки нужен интернет. Загрузка и подготовка клиента могут занять несколько минут.
3. В TLauncher выберите **SoloLeveling-Cinema-1.1.0** и нажмите **Играть**. Если лаунчер не открылся сам, запустите его обычным способом. При первом запуске он докачает игровые ресурсы. Создайте новый мир Сеула, чтобы увидеть оформление новых кварталов.

Для нестандартного расположения игры перетащите папку с каталогами `versions` и `libraries` на Install.cmd вместо двойного щелчка. По умолчанию используется `%APPDATA%\.minecraft`. Создавать модпак в TL MODS не требуется.

## Что входит в Cinema

- Minecraft Java 1.21.1 и [NeoForge 21.1.262](https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.262/). Если в TLauncher ещё нет java-runtime-delta, установщик временно загружает Temurin 21 x64. Для игры оставьте автоматический выбор Java 21.
- 17 модов, включая [Monarchs Legacy 1.2.0](https://www.curseforge.com/minecraft/mc-mods/monarchs-legacy/files/9636054), ShadowRelease, SeoulGenFix, SeoulFacades, SeoulTraffic и SeoulVisuals. Установщик загружает сторонние моды и шейдер с проверкой SHA-256.
- Семь поместий Cinema, фасады, уличное покрытие, транспорт Blue Seoul, городские звуки и освещение. Русский язык и ресурс-пак Monarchs Legacy RU включены сразу.
- Iris, Sodium и Complementary Reimagined r5.10.1. В профиле выбраны дальность прорисовки 32 чанка, масштаб интерфейса 2 и ограничение 120 кадров/с. Если игра тормозит, уменьшите дальность или отключите шейдер.
- **Общая громкость изначально 0%**, как в исходном профиле. Поднимите её в настройках звука. Меню системы открывается клавишей R, системный инвентарь клавишей I.

Профиль хранится в `versions\SoloLeveling-Cinema-1.1.0`. Существующие версии, миры и библиотеки не перезаписываются. Если папка уже существует, установка пропускается. При сбое загрузки проверьте соединение и повторите установку. Для отката выберите прежнюю версию в TLauncher.

## Для разработчиков

Для сборки нужны Python 3.11+, локальный профиль `Monarchs Legacy RU 1.2.0` с зависимостями и JDK 21 в java-runtime-delta. Ресурсы хранятся в выпуске Cinema. Распакуйте его в `build/input`. Два файла из `seoul_traffic/dependencies.json` поместите в `seoul_traffic/build/deps`. Из корня проекта выполните

```powershell
python package_release.py --prepare
$env:SHADOW_CINEMA_ESTATE_RESOURCES = (Resolve-Path build/cinema/assets).Path
python -m shadow_release.build_addon
python -m shadow_release.check
python -m shadow_release.probe
python -m seoul_generation.build_fix
python -m seoul_facades.build_addon
python -m seoul_visuals.build_addon
python -m seoul_traffic.build_addon
python -m unittest test_release
python package_release.py
```

Итоговый архив появится в `build/SoloLeveling.zip`. Файл `cinema.json` фиксирует список проверенных ресурсов, настроек и внешних загрузок.
