# Проверенные зависимости SOL-02

Локальный исходный JAR Monarchs Legacy 1.2.0 от Trollleur1 имеет размер 50 488 972 байта и SHA-1 `f9332356141c05a05f7944aab5f3de023b33fce5`. Из JAR прочитана зависимость от Minecraft 1.21.1 и NeoForge от 21.1.249. В репозитории используется 21.1.262. В профиле ShadowRelease был 1.0.0, для совместных прогонов собран ShadowRelease 1.1.0 из ветки. Русский пак `Monarchs-Legacy-RU-1.2.0.zip` взят из профиля зависимостей для чтения. В профиле не обнаружено каталога `shaderpacks`.

В списке автора последний файл 1.2.0 от 15 ноября 2026 года. Разметка NET, различие со старыми мирами и перечисленные в журнале изменения — сведения автора. В исходной выдаче и проектах Trollleur1 отдельный более новый Сеул для 1.2.0 не найден. Полный текст комментариев и сведения CurseTools инструмент просмотра не вернул. В отчёт пробы вошли команды `/sg seoul` и значения `SeoulEra` для синтетических миров. [Файлы проекта](https://www.curseforge.com/minecraft/mc-mods/monarchs-legacy/files/all) · [Журнал 1.2.0](https://www.curseforge.com/minecraft/mc-mods/monarchs-legacy/files/9636054) · [Проекты автора](https://www.curseforge.com/members/trollleur1/projects)

Фикс SOL-01 `seoulgenfix-0.1.0.jar` уже был доступен в локальном профиле. Его SHA-256 `c021e694950351d30a85ae2842bf59791d2dd489b15952180cb788fafe0f3354`. SOL-02 проверяет собственный проход после генерации дизайна 3 и дополнительно загружается вместе с фиксом. Аддон SOL-01 исправляет палитру шаблонов. [Исходная проверка API NeoForge](https://docs.neoforged.net/docs/1.21.1/resources/)

## Выбор содержания

| Сцена | Уже сделано в 1.2.0 | Добавлено SOL-02 |
| --- | --- | --- |
| Больница и Ассоциация | Фасад, медицинский знак, стойки, сиденья, лестница, мебель | Накладки, навигация, дежурный свет и плитка у прохода |
| Торговля | Витрины, полки, стойки, NPC и вывески | Козырёк, неглубокое меню, рифлёная рама, подсветка за реальным стеклом |
| Жильё и остановка | План участков, стёкла, лавка, павильон и маршруты | Жалюзи по этажам, детали подъезда и двусторонняя табличка существующей линии |
| Транспорт и звук | `StreetLife`, `StreetClock`, `StreetSignal`, `Driver`, `WalkPath` и звуки Minecraft | Стоп-сигналы, фон кварталов, сухие и мокрые шины, шипение реальной остановки автобуса и сигнал у перехода |

`StreetLife.onLevelTick` обрабатывает игроков по очереди и пропускает наблюдателей. Из него вызывается штатный подбор машин для ближайших районов. Клиентская скорость берётся из изменения уже интерполированного пути `VehicleEntity.travelled`. В серверной части `Driver.step` проверяет светофор и пешехода. Остановка автобуса берётся из `Driver.dwelling`, а номер из того же `TransitLines.busNet`, который использует `SeoulTransit`. В фактическом TOML контрольного профиля `vehiclesPerDistrict=3`, `trafficDistance=64.0`, `passersby=4`, `errands=true`. Эта конфигурация используется для контроля. Просмотр JAR не нашёл отдельного исходного `assets/monarchslegacy/sounds.json`.

## Оценка внешних решений

Метаданные версий и лицензий сверены с API Modrinth. Строки ниже показывают применимость отдельных файлов и вывод из осмотра штатного набора.

| Файл | Дата и условия | Решение |
| --- | --- | --- |
| [Chipped 4.0.2](https://modrinth.com/mod/chipped/version/eqVowbGc) | 15.10.2024, NeoForge 1.21.1, ARR, Athena и Resourceful Lib | В городе достаточно камня и отделки. Добавление каталога не создаёт места для декора. |
| [Macaw’s Windows 2.4.2](https://modrinth.com/mod/macaws-windows/version/rQUE4LCz) | 10.12.2025, NeoForge 1.21.1, ARR | Сохранены штатное стекло и его проходы. Жалюзи ставятся за существующим проёмом. |
| [Handcrafted 4.0.3](https://modrinth.com/mod/handcrafted/version/JfqnpP2Z) | 22.03.2025, NeoForge 1.21.1, Terrarium Licence, Resourceful Lib | Стойки, кассы и сиденья уже есть в подтверждённых зданиях. |
| [Another Furniture 4.0.3](https://modrinth.com/mod/another-furniture/version/cugGiMKt) | 23.09.2026, NeoForge 1.21.1, собственная лицензия проекта | Штатная мебель сохраняет доступ к NPC и не добавляет обязательной зависимости сохранения. |
| [AmbientSounds 6.4.1](https://modrinth.com/mod/ambientsounds/version/T5hbW7m4) | 19.12.2026, NeoForge 1.21.1, LGPL-3.0-only, CreativeCore | Нужен контекст квартала и реального движения. Использован локальный фон с отдельным выключателем. |
| [Sound Physics Remastered 1.5.5](https://modrinth.com/mod/sound-physics-remastered/version/FzWntP3D) | 08.12.2026, NeoForge 1.21.1, GPL-3.0-only | Акустический мод не создаёт городских событий. Звуковая сцена проверяется с обычным звуковым движком. |

Iris, Sodium, MakeUp и Complementary размещались только в тестовых каталогах. Контрольные суммы, ссылки и внешние обязательные зависимости сохранены в [манифесте](../../seoul_visuals/graphics.json). JAR Iris 1.8.12 декларирует диапазон Minecraft `[1.21,1.21.1)`. Указанная официальная пара фактически загрузилась на NeoForge 21.1.262 и открыла мир 1.21.1. Проверка проводилась с исходным файлом. [Iris 1.8.12](https://modrinth.com/mod/iris/version/t3ruzodq) · [Sodium 0.6.13](https://modrinth.com/mod/sodium/version/Pb3OXVqC) · [Настройки шейдеров Iris](https://shaders.properties/current/reference/miscellaneous/block_properties/)
