# Solo Leveling для TLauncher · Windows

**[Скачать SoloLeveling.zip](https://github.com/jiggerman/Sololeveling/releases/latest/download/SoloLeveling.zip)** · [Все выпуски](https://github.com/jiggerman/Sololeveling/releases)

1. В TLauncher откройте **TL MODS → Создать**. Создайте отдельную пустую сборку с именем `SoloLeveling`. Выберите Minecraft **1.21.1**, **NeoForge 21.1.262** и Java 21. Запустите до главного меню и закройте игру. Если нужной версии загрузчика нет в списке, понадобится отдельно подготовленный профиль с [NeoForge 21.1.262](https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.262/neoforge-21.1.262-installer.jar).
2. Распакуйте **SoloLeveling.zip** в новую папку и дважды щёлкните **Install.cmd**. Нужен интернет. Если появится путь к пустой папке `versions\SoloLeveling\mods`, проверьте его и введите **y**.
3. При сообщении **Ready** выберите сборку SoloLeveling в TLauncher и нажмите **Играть**. Создайте новый мир.

Если установщик написал **Manual installation**, он подготовил папку `mods` рядом с Install.cmd. Через [ручную установку TL MODS](https://tlauncher.org/en/news_26/modpack-system_5100.html) добавьте все три JAR из неё в пустую сборку с указанными версиями. Это подходит и для нестандартной папки игры. Существующие файлы установщик не перезаписывает.

В ZIP входят ShadowRelease 1.1.0 и SeoulGenFix 0.1.0. Установщик загружает [Monarchs Legacy 1.2.0 от trollleur1](https://www.curseforge.com/minecraft/mc-mods/monarchs-legacy/files/9636054) и проверяет SHA-256. При сбое сети скачайте этот файл вручную, положите `monarchslegacy-1.2.0.jar` рядом с Install.cmd и повторите запуск.

Minecraft, TLauncher, приватные ресурсы поместий Cinema и отдельный перевод базового мода в архив не входят. Русские строки ShadowRelease включены. Для отката выберите прежнюю сборку. Не открывайте старые миры с другим набором модов.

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
