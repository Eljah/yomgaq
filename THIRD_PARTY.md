# Сторонние компоненты и данные

Проверено 14 декабря 2026 года для зависимостей текущего `pom.xml`. Здесь перечислены 11 runtime-артефактов, включаемых Maven Shade, встроенные уведомления Jackson, локальная копия Leaflet и атрибуция данных OpenStreetMap. JUnit относится к тестам; Maven plugins и JDK не включены в этот перечень библиотек приложения.

Этот документ фиксирует условия сторонних компонентов и **не назначает лицензию новому исходному коду Yomgaq**. Названия лицензий взяты из опубликованных POM, текстов конкретных upstream-релизов и заголовков опубликованных source JAR.

## Runtime-зависимости

В колонке «Источник» указаны опубликованный POM и исходники именно используемой версии. Source JAR не включены в git: ссылки позволяют получить их независимо. Локальные тексты лицензий и исходные notices находятся в [src/main/resources/licenses](src/main/resources/licenses).

| Maven-координаты | Версия | Заявленная лицензия | Первичные источники |
| --- | --- | --- | --- |
| `org.openstreetmap.osmosis:osmosis-pbf` | `0.49.2` | Public Domain; точная оговорка upstream в `copying.txt` | [POM](https://repo.maven.apache.org/maven2/org/openstreetmap/osmosis/osmosis-pbf/0.49.2/osmosis-pbf-0.49.2.pom), [source JAR](https://repo.maven.apache.org/maven2/org/openstreetmap/osmosis/osmosis-pbf/0.49.2/osmosis-pbf-0.49.2-sources.jar) |
| `org.openstreetmap.osmosis:osmosis-core` | `0.49.2` | Public Domain; точная оговорка upstream в `copying.txt` | [POM](https://repo.maven.apache.org/maven2/org/openstreetmap/osmosis/osmosis-core/0.49.2/osmosis-core-0.49.2.pom), [source JAR](https://repo.maven.apache.org/maven2/org/openstreetmap/osmosis/osmosis-core/0.49.2/osmosis-core-0.49.2-sources.jar) |
| `org.openstreetmap.pbf:osmpbf` | `1.5.0` | POM: LGPL 3.0; исходные заголовки: LGPL-3.0-or-later; `.proto` — MIT | [POM](https://repo.maven.apache.org/maven2/org/openstreetmap/pbf/osmpbf/1.5.0/osmpbf-1.5.0.pom), [source JAR](https://repo.maven.apache.org/maven2/org/openstreetmap/pbf/osmpbf/1.5.0/osmpbf-1.5.0-sources.jar) |
| `com.google.protobuf:protobuf-java` | `3.25.0` | BSD-3-Clause, указанная в родительском POM | [parent POM](https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-parent/3.25.0/protobuf-parent-3.25.0.pom), [source JAR](https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-java/3.25.0/protobuf-java-3.25.0-sources.jar) |
| `net.sf.jpf:jpf` | `1.5` | POM: LGPL 2.1; исходные заголовки: LGPL-2.1-or-later | [POM](https://repo.maven.apache.org/maven2/net/sf/jpf/jpf/1.5/jpf-1.5.pom), [source JAR](https://repo.maven.apache.org/maven2/net/sf/jpf/jpf/1.5/jpf-1.5-sources.jar) |
| `commons-logging:commons-logging` | `1.0.4` | Apache License 2.0 | [POM](https://repo.maven.apache.org/maven2/commons-logging/commons-logging/1.0.4/commons-logging-1.0.4.pom), [source JAR](https://repo.maven.apache.org/maven2/commons-logging/commons-logging/1.0.4/commons-logging-1.0.4-sources.jar) |
| `org.locationtech.jts:jts-core` | `1.20.0` | Eclipse Public License 2.0 **OR** Eclipse Distribution License 1.0 | [parent POM](https://repo.maven.apache.org/maven2/org/locationtech/jts/jts/1.20.0/jts-1.20.0.pom), [source JAR](https://repo.maven.apache.org/maven2/org/locationtech/jts/jts-core/1.20.0/jts-core-1.20.0-sources.jar), [upstream licensing](https://github.com/locationtech/jts/blob/1.20.0/LICENSES.md) |
| `com.fasterxml.jackson.core:jackson-databind` | `2.20.1` | Apache License 2.0 | [POM](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-databind/2.20.1/jackson-databind-2.20.1.pom), [source JAR](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-databind/2.20.1/jackson-databind-2.20.1-sources.jar) |
| `com.fasterxml.jackson.core:jackson-core` | `2.20.1` | Apache License 2.0; дополнительные встроенные notices ниже | [POM](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-core/2.20.1/jackson-core-2.20.1.pom), [source JAR](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-core/2.20.1/jackson-core-2.20.1-sources.jar) |
| `com.fasterxml.jackson.core:jackson-annotations` | `2.20` | Apache License 2.0 | [POM](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-annotations/2.20/jackson-annotations-2.20.pom), [source JAR](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-annotations/2.20/jackson-annotations-2.20-sources.jar) |
| `it.unimi.dsi:fastutil` | `8.5.15` | Apache License 2.0 | [POM](https://repo.maven.apache.org/maven2/it/unimi/dsi/fastutil/8.5.15/fastutil-8.5.15.pom), [source JAR](https://repo.maven.apache.org/maven2/it/unimi/dsi/fastutil/8.5.15/fastutil-8.5.15-sources.jar), [release license](https://github.com/vigna/fastutil/blob/8.5.15/LICENSE-2.0) |

Транзитивные цепочки: `osmosis-pbf → osmpbf/protobuf-java`, `osmosis-core → jpf → commons-logging`, `jackson-databind → jackson-core/jackson-annotations`. У osmpbf собственный POM запрашивает protobuf `3.13.0`; фактически выбранный и упакованный вариант — `3.25.0` из osmosis-pbf. Опциональные зависимости commons-logging не перечислены как включённые библиотеки.

## Сохранённые тексты и особенности upstream

- **Osmosis:** [copying.txt](src/main/resources/licenses/osmosis-core-0.49.2/copying.txt) взят из [релиза 0.49.2](https://github.com/openstreetmap/osmosis/blob/0.49.2/osmosis/src/dist/copying.txt). Он содержит public-domain dedication и разрешение на любое использование там, где такое посвящение юридически невозможно; это не заявление CC0. Текст отдельно исключает сторонние библиотеки. Сохранены опубликованные POM и исходные legal headers обоих модулей.
- **OSM-binary / osmpbf:** [LICENSE](src/main/resources/licenses/osmpbf-1.5.0/LICENSE) — LGPL 3 из [тега v1.5.0](https://github.com/openstreetmap/OSM-binary/blob/v1.5.0/LICENSE). Вместе с ним сохранён [GPL 3](src/main/resources/licenses/osmpbf-1.5.0/GPL-3.0.txt), включаемый условиями LGPL 3. [SOURCE-NOTICES.txt](src/main/resources/licenses/osmpbf-1.5.0/SOURCE-NOTICES.txt) сохраняет точные copyright/license-заголовки Java и MIT-разрешение исходных `.proto`.
- **JPF:** [LGPL 2.1](src/main/resources/licenses/jpf-1.5/LGPL-2.1.txt) получена у [Free Software Foundation](https://www.gnu.org/licenses/old-licenses/lgpl-2.1.txt). Формулировка «2.1 or any later version» и copyright Dmitry Olshansky сохранены из опубликованного `jpf-1.5-sources.jar` в [SOURCE-NOTICES.txt](src/main/resources/licenses/jpf-1.5/SOURCE-NOTICES.txt).
- **Protocol Buffers:** [LICENSE](src/main/resources/licenses/protobuf-java-3.25.0/LICENSE) — точный текст [upstream v25.0](https://github.com/protocolbuffers/protobuf/blob/v25.0/LICENSE), соответствующий Java-артефакту 3.25.0; версия и BSD-3-Clause подтверждены опубликованными POM и source JAR.
- **JTS:** сохранены [EPL 2.0](src/main/resources/licenses/jts-core-1.20.0/LICENSE_EPLv2.txt), [EDL 1.0](src/main/resources/licenses/jts-core-1.20.0/LICENSE_EDLv1.txt), [LICENSES.md](src/main/resources/licenses/jts-core-1.20.0/LICENSES.md) тега 1.20.0 и исходные copyright-заголовки. Указанное upstream **OR** означает альтернативы, а не требование применять обе лицензии одновременно.
- **Jackson и Commons Logging:** все найденные `LICENSE`/`NOTICE` извлечены из используемых binary JAR без изменения содержимого. Они размещены в каталогах отдельных артефактов, поэтому одинаковые имена в `META-INF` не уничтожают чужие notices при сборке общего JAR.
- **Fastutil:** сохранён полный [LICENSE-2.0](src/main/resources/licenses/fastutil-8.5.15/LICENSE-2.0) тега 8.5.15 и опубликованный POM.

### Встроенные компоненты Jackson Core

Jackson Core уже содержит перепакованную копию FastDoubleParser. Из его JAR сохранены [FastDoubleParser-LICENSE](src/main/resources/licenses/jackson-core-2.20.1/META-INF/FastDoubleParser-LICENSE), [FastDoubleParser-NOTICE](src/main/resources/licenses/jackson-core-2.20.1/META-INF/FastDoubleParser-NOTICE) и [thirdparty-LICENSE](src/main/resources/licenses/jackson-core-2.20.1/META-INF/thirdparty-LICENSE): FastDoubleParser и fast_float — MIT, используемые части bigint — BSD 2-Clause. NOTICE также ссылается на fast_double_parser под Boost Software License; [этот текст](src/main/resources/licenses/jackson-core-2.20.1/fast_double_parser-LICENSE.BSL) сохранён из точного upstream commit, указанного в NOTICE.

Самостоятельная версия встроенного FastDoubleParser не установлена из опубликованного POM/лицензионных файлов; здесь она не предположена. Проверяемая поставка — `jackson-core:2.20.1`, его исходные notices и их контрольные суммы.

## Leaflet

Локальная копия **Leaflet 1.9.4** распространяется под **BSD 2-Clause**. Исходный [LICENSE тега v1.9.4](https://github.com/Leaflet/Leaflet/blob/v1.9.4/LICENSE) сохранён в [vendor/leaflet/LICENSE](src/main/resources/web/vendor/leaflet/LICENSE) и [licenses/leaflet-1.9.4/LICENSE](src/main/resources/licenses/leaflet-1.9.4/LICENSE). Нормализованное содержимое совпадает; исходные copyright Volodymyr Agafonkin и CloudMade сохранены.

## OpenStreetMap: данные и атрибуция

**© [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).** База OpenStreetMap доступна на условиях **[Open Data Commons Open Database License 1.0](https://opendatacommons.org/licenses/odbl/1-0/)**. Это относится к данным OSM и производным наборам, отдельно от лицензий Java/JavaScript-библиотек и нового кода приложения.

При публикации карт сохраняется видимая атрибуция с указанием OSM; при передаче данных сохраняются сведения об источнике и ссылка на ODbL. Первичные требования: [OSM copyright](https://www.openstreetmap.org/copyright), [OSMF attribution guidelines](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines), полный текст ODbL, включая условия для производных баз. Локальный [ATTRIBUTION.txt](src/main/resources/licenses/openstreetmap/ATTRIBUTION.txt) содержит эти ссылки и подпись. Сведения о конкретном входном файле и его времени находятся в отчёте загрузки, а не выводятся из лицензии.

## Происхождение и воспроизводимая сборка

[SOURCES.json](src/main/resources/licenses/SOURCES.json) фиксирует для каждого сохранённого текста путь, URL первичного источника, SHA-256, размер и способ получения. Для извлечённых notices указаны путь внутри JAR и SHA-256 архива; для legal headers — source JAR и число различных заголовков. Полные опубликованные POM сохранены рядом с соответствующими лицензиями; у JTS и protobuf добавлены родительские POM, содержащие license declaration. Legal-header extracts содержат только уведомления, без реализации библиотек.

Fat JAR собирается из полного исходного проекта по `pom.xml` командой `mvn package`. Версии прямых зависимостей указаны в POM; транзитивную версию можно явно переопределить стандартной зависимостью Maven и пересобрать приложение. Ссылки выше дают исходники соответствующих библиотек для замены и пересборки. Исходники сторонних библиотек в этом проекте не редактировались; упаковка выполняется Maven Shade. При обновлении зависимостей следует обновлять эту таблицу, тексты и манифест происхождения вместе с версиями.
