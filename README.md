# Solo Leveling для TLauncher · Windows x64

**[Скачать SoloLeveling.zip](https://github.com/jiggerman/Sololeveling/releases/latest/download/SoloLeveling.zip)** · [Все выпуски](https://github.com/jiggerman/Sololeveling/releases)

1. Закройте игру и TLauncher. Распакуйте **SoloLeveling.zip** в отдельную папку.
2. Дважды щёлкните **Install.cmd** и дождитесь сообщения **Installed SoloLeveling-1.1.0**. Первая установка займёт несколько минут, нужен интернет.
3. В TLauncher выберите **SoloLeveling-1.1.0** в списке версий и нажмите **Играть**. Если лаунчер не открылся сам, запустите его обычным способом. При первом запуске он докачает игровые ресурсы. Создайте новый мир.

Установщик использует `%APPDATA%\.minecraft`. Если в настройках TLauncher указана другая папка игры, перетащите **эту папку** на Install.cmd вместо двойного щелчка. Выбирайте каталог, содержащий `versions` и `libraries`. Сборка появится как локальная версия. Создавать модпак в TL MODS не требуется.

## Что устанавливается

- Minecraft Java 1.21.1 и [NeoForge 21.1.262](https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.262/) через официальный установщик. Если в TLauncher ещё нет java-runtime-delta, установщик временно загружает Temurin 21 x64. Для запуска игры оставьте автоматический выбор Java 21.
- [Monarchs Legacy 1.2.0](https://www.curseforge.com/minecraft/mc-mods/monarchs-legacy/files/9636054) с CurseForge, ShadowRelease 1.1.0 и SeoulGenFix 0.1.0. Контрольные суммы установщика NeoForge, временной Java и Monarchs Legacy проверяются по SHA-256.

Профиль, моды и миры находятся в `versions\SoloLeveling-1.1.0`. Установщик добавляет недостающие библиотеки в общий каталог и не перезаписывает существующие файлы. Если папка профиля уже существует, повторный запуск оставит её без изменений. При сбое загрузки проверьте соединение и повторите установку. Для отката выберите прежнюю версию в TLauncher.

В архив не входят TLauncher, файлы Minecraft, приватный каталог поместий Cinema и отдельный перевод базового мода. Русские строки ShadowRelease включены.

## Для разработчиков

**Code → Download ZIP** содержит исходники. Для локальной сборки нужны стандартный каталог TLauncher, профиль `Monarchs Legacy RU 1.2.0` с зависимостями и JDK 21 в java-runtime-delta. Из корня проекта выполните по порядку

```powershell
python -m shadow_release.build_addon
python -m shadow_release.check
python -m shadow_release.probe
python -m seoul_generation.build_fix
python -m unittest test_release
python package_release.py
```

Готовый архив появится в `build/SoloLeveling.zip`. Для публичной сборки оставьте переменную `SHADOW_CINEMA_ESTATE_RESOURCES` пустой.
