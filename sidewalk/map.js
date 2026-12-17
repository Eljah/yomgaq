'use strict';
const $=id=>document.getElementById(id),params=new URLSearchParams(location.search),decoder=new TextDecoder();
const messages={
  "tt": {
    "page": "Казан · Җәяүлеләр челтәре",
    "stamp": "КАЗАН · 13.12.2026",
    "heading": "Җәяүлеләр челтәре",
    "fresh": "Профильләр · 2026",
    "old": "Архив · 2025",
    "walk": "Җәяүле кайдан бара?",
    "all": "Тротуар, юл кырые һәм грунт",
    "road": "Тротуар һәм юл кырые",
    "soil": "Тротуар һәм грунт юллар",
    "paved": "Тротуар гына",
    "cars": "Автомобиль юллары гына",
    "metric": "Нәрсәне чагыштырабыз?",
    "length": "Уртача юл озынлыгы",
    "elbow": "Терсәк индексы",
    "reach": "Челтәрнең барып җитәрлек өлеше",
    "extra": "Өстәмә юл озынлыгы",
    "logScale": "Логарифмик шкала",
    "lines": "Сызыклар",
    "points": "Нокталар",
    "km": "км",
    "alpha": "Катлам куелыгы",
    "base": "Нигез картасы",
    "labels": "Язулар",
    "city": "Бөтен шәһәр",
    "center": "Үзәк",
    "north": "Мәскәү районы",
    "method": "Карта нәрсә күрсәтә?",
    "radius": "Һәр нокта тирәсендә 1 км радиуслы түгәрәк эченә кергән беренче профиль челтәрен тулысынча алабыз. Маршрут түгәрәктән читкә дә чыга ала. Һәр максат ноктасы озынлыгы 20 метрга кадәр булган юл өлешен күрсәтә. Бу өлеш озынрак булган саен, аның исәпкә йогынтысы да зуррак.",
    "network": "Архив картасы чикләрендәге челтәр озынлыгын юл өлешләренең урта нокталары буенча исәплибез. Маршрут эзләгәндә барлык мәгълүматны кулланабыз. Тротуарларга җәяүлеләр урамнары, юллары, кичүләре һәм баскычлар да керә. Тротуар юл сызыгында билгеләнсә, юл күчәреннән 3 м читтә шартлы сызык төзибез. Ике якны билгеләнгән кичүләрдә тоташтырабыз.",
    "side": "Юлның кайсы ягын сайлыйбыз?",
    "orientation": "OSM сызыгы юнәлеше буенча юл күчәреннән 1,5 м уңга күчәбез. Шул ук кырыйдан ике якка да барырга мөмкин. OSM сызыгының юнәлеше машиналар хәрәкәте юнәлешеннән аерылырга мөмкин.",
    "turns": "Бер үк юл буйлап барганда яннан кушылган юл турыннан үтеп китәргә һәм борылышта шул ук юлдан дәвам итәргә була. Төрле сызыклар тоташканда урамның юнәлешен, исемен һәм төрен тикшерәбез. Уң кырыйдан янәшәдәге уң тармакка борылырга мөмкин. Юл аша сулга борылу яки каршы якка чыгу өчен билгеләнгән кичү кирәк. Бер чатта берничә борылышны бер-бер артлы ясарга ярамый. Бер үк highway=footway, footway=sidewalk сызыгы уртак төендә 30° ка кадәр тайпылып дәвам итсә һәм мондагы барлык исәпкә алынган автомобиль юллары highway=service булса, беренче ике профильдә тротуар өзелми. crossing=no бу бәйләнешне тыя. Аерым тротуар сызыклары автомат рәвештә кушылмый. Бишенче профильдә юллар элеккечә калды, өстәмә юл яңартылган беренче профиль белән чагыштырыла.",
    "two": "Юл кырыеннан бармый торган ике профиль",
    "original": "«Тротуар һәм грунт юллар» һәм «Тротуар гына» профильләре элеккечә калды. Аларда барып җитәрлек өлешне һәм өстәмә юлны исәпләү өчен юл кырыйларын үзгәрткәнче булган челтәр кулланыла. Калган өч профильдә челтәр яңартылды. Профильне алыштырганда беркетелгән нокта башка урамга күчми.",
    "carsInfo": "Җәяүле автомобиль юлларының кырыеннан, шул исәптән рөхсәт ителгән ишегалды юлларыннан бара. Тротуарлар, җәяүле юллары, сукмаклар, track юллары, грунт юллар, unpaved тамгалы һәм җәяүлеләргә яисә машиналарга тыелган юллар кертелми. Өслек төре күрсәтелмәсә, юлны исәпкә алабыз. Кичү ике якны уртак төендә тоташтыра, аерым җәяүле юлы өстәми. OSM сызыкларының юнәлеше яки мәгълүмат җитмәү аркасында өзеклекләр булырга мөмкин.",
    "surface": "Грунтка туфрак, үлән, ком һәм пычрак керә. Өслеге күрсәтелмәгән яки unpaved дип билгеләнгән path һәм track юлларын, grade1 очрагыннан тыш, грунт дип саныйбыз. Өслеге күрсәтелмәгән гадәти footway юлларын, билгеләнгән тротуарларны һәм кичүләрне калдырабыз. Грунтлы автомобиль юлыннан бару өчен җәяүле грунттан да, юл кырыеннан да барырга әзер булырга тиеш.",
    "math": "Юл озынлыгы — барып җитеп булган нокталарга кадәрге юлларның уртача озынлыгы. Терсәк индексы — һәр ноктага юл озынлыгының туры арага чагыштырмасын алып исәпләнгән уртача күрсәткеч. 1,5 булса, юл уртача 50% ка озынрак. Челтәрнең барып җитәрлек өлеше түгәрәк эчендәге төп челтәр озынлыгының ничә процентына барып җитеп булганын күрсәтә. Төшереп калдырылган юллар да гомуми озынлыкка керә.",
    "compare": "Өстәмә юлны исәпләгәндә ике профильдә дә үтеп булган бер үк араны беренче профиль белән чагыштырабыз. Элемтә югалуын челтәрнең барып җитәрлек өлешеннән күреп була. Логарифм алыр алдыннан барып җитеп булмаган өлешкә 1 процент пункты, өстәмә юлга 10 м кушабыз. Беркая да барып җитеп булмаган нокталар буялмый. Шкала чикләреннән чыккан күрсәткечләргә читтәге төсләр бирелә. Панель иң якын төеннең күрсәткечен бирә.",
    "warning": "Чыганак — 13.12.2026 көнендәге OSM мәгълүматы. Бөтен юллар һәм чикләүләр дә күрсәтелмәгән. Карта модельләрне чагыштыру өчен төзелгән. Аны юл күрсәткеч итеп кулланмагыз.",
    "archive": "PedestrianIntensityApp архивы, 2025 елның сентябре. Сызыкларның төсләре баштагы PNG файлындагыча калды. Нокталар журналдан торгызылды. Архивта җәяүлеләргә ярамаган юллар, бер пиксельдә кушылган аралар һәм үлчәү берәмлекләрендә хаталар булырга мөмкин. Яңа профильләр белән аерма шәһәрнең вакыт узу белән ничек үзгәргәнен күрсәтми.",
    "hint": "Ноктаны беркетеп, профильләрне чагыштыру өчен картага басыгыз. Тагын бер кат баскач, нокта ычкына.",
    "credit": "Нигез картасы · ",
    "loading": "Карта йөкләнә…",
    "nearest": "Иң якын төен",
    "hover": "Курсорны картага китерегез яки картага басыгыз",
    "zoomIn": "Якынайту",
    "zoomOut": "Ерагайту",
    "allText": "Җәяүле тротуардан, автомобиль юлының уң кырыеннан һәм грунт юллардан бара.",
    "roadText": "Җәяүле тротуардан һәм юлның уң кырыеннан бара, грунт юлларга керми.",
    "soilText": "Җәяүле тротуардан һәм грунт юллардан бара, автомобиль юлы кырыена чыкмый.",
    "pavedText": "Җәяүле тротуардан һәм башка җәяүле юлларыннан гына бара.",
    "carsText": "OSM сызыгы юнәлеше буенча автомобиль юлының уң кырыеннан гына барабыз. Тротуарлар, сукмаклар һәм аерым җәяүле юллары керми.",
    "retry": "Мәгълүматның бер өлеше йөкләнмәде · кабатлау",
    "png": "Баштагы PNG · 20 000 × 20 000",
    "journal": "Журнал · 250 285 төен",
    "log": "Логарифмик",
    "linear": "Сызыкча",
    "legend": " шкала · стандарт чикләр. Зәңгәр төс — кыскарак юл, кызыл төс — озынрак юл.",
    "oldStamp": "КАЗАН · 09 / 2025",
    "m": "м",
    "extent": "Архив чикләрендә · ",
    "circle": " км · радиус 1 км",
    "lengthNote": "Барып җитәрлек нокталарга кадәрге уртача юл. Кызыл төс озынрак юлны күрсәтә.",
    "elbowNote": "Юл озынлыгын туры арага бүләбез. Төс кызылрак булган саен, әйләнеч юл озынрак.",
    "reachNote": "Беренче профиль челтәренең барып җитәрлек өлеше. Кызыл төс бу өлешнең азрак булуын күрсәтә.",
    "extraNote": "Уртак нокталарга барганда беренче профильгә караганда күпмегә озынрак юл үтәбез.",
    "originalNote": " Юл кырыйлары үзгәргәнче булган челтәр белән чагыштырабыз.",
    "carsNote": "Уртача озынлык барып җитәрлек нокталар өчен генә исәпләнә. Юл кыска булса, бу урынның челтәрдән өзелгән булуы мөмкин. Барып җитәрлек өлешне тикшерегез.",
    "zero": "Бу беренче профиль. Өстәмә юл нульгә тигез.",
    "unsupported": "Браузерда DecompressionStream булырга тиеш",
    "pinned": "Төен беркетелде",
    "kmSuffix": " км",
    "nodes": "Барып җитәрлек төеннәр · ",
    "empty": "Якында төеннәр юк",
    "outside": "Нокта бу профиль челтәренә керми",
    "mSuffix": " м",
    "path": "Юл ",
    "index": " · индекс ",
    "available": "\nБарып җитәрлек өлеш ",
    "detour": " · өстәмә юл ",
    "none": "Барып җитәрлек нокталар юк",
    "guide": "Исәпләү ысулы, күрсәткечләр һәм графлар",
    "panel": "Карта белән идарә итү",
    "language": "Тел"
  },
  "ru": {
    "page": "Казань · Пешеходная сеть",
    "stamp": "КАЗАНЬ · 13.12.2026",
    "heading": "Пешеходная сеть",
    "fresh": "Профили · 2026",
    "old": "Архив · 2025",
    "walk": "Как пойдёт пешеход",
    "all": "Тротуар, край дороги и грунт",
    "road": "Тротуар и край дороги",
    "soil": "Тротуар и грунт",
    "paved": "Только тротуар",
    "cars": "Только проезжие автодороги",
    "metric": "Что сравниваем",
    "length": "Средняя длина пути",
    "elbow": "Индекс локтя",
    "reach": "Доля достижимой сети",
    "extra": "Дополнительный перепробег",
    "logScale": "Логарифмическая шкала",
    "lines": "Линии",
    "points": "Точки",
    "km": "км",
    "alpha": "Непрозрачность",
    "base": "Подложка",
    "labels": "Подписи",
    "city": "Весь город",
    "center": "Центр",
    "north": "Московский",
    "method": "Что показывает карта",
    "radius": "Для каждой точки берём всю сеть первого профиля в круге радиусом 1 км. Маршрут может выходить за круг. Каждая цель представляет участок длиной до 20 м. Вклад цели пропорционален длине участка.",
    "network": "В пределах старой карты показана длина сети по серединам интервалов. Для поиска маршрутов используется вся выгрузка. Тротуар включает пешеходные улицы, дорожки, переходы и лестницы. При явной разметке тротуара вдоль оси дороги построена виртуальная линия в 3 м от оси. Связи между сторонами создаются на отмеченных переходах.",
    "side": "Как выбирается обочина",
    "orientation": "Обочина проходит в 1,5 м справа по направлению линии OSM. По ней можно идти в обе стороны. Направление разметки в OSM может отличаться от движения автомобилей.",
    "turns": "Вдоль той же дороги можно пройти прямо мимо бокового выезда и продолжить путь на изгибе. На стыке разных линий проверяем направление, название и класс улицы. Из правой обочины можно выйти на соседнее правое ответвление. Левый поворот через проезжую часть и переход к встречной обочине требуют обозначенного перехода. На одном перекрёстке нельзя соединить несколько поворотов подряд. Если одна линия highway=footway с footway=sidewalk продолжается в общем узле с отклонением до 30° и все учтённые автомобильные ветви здесь имеют highway=service, проход по тротуару сохраняется в первых двух профилях. Явный crossing=no блокирует это соединение. Разные линии тротуара автоматически не склеиваются. В пятом профиле пути прежние, но перепробег сравнивается с обновлённым первым профилем.",
    "two": "Два профиля без обочин",
    "original": "«Тротуар и грунт» и «Только тротуар» сохранены в исходной версии. Для доли достижимости и перепробега в них используется исходная сеть сравнения до изменения обочин. Остальные три профиля используют обновлённую сеть. При переключении закреплённая точка не переносится на другую улицу.",
    "carsInfo": "Пешеход идёт по краю автодорог, включая разрешённые дворовые проезды. Исключены тротуары, пешеходные дорожки, тропы, пути track, грунт, unpaved и дороги с указанным запретом для пешеходов или автотранспорта. Отсутствие метки покрытия считаем допустимым. Переход соединяет стороны в общем узле и не добавляет в этот профиль пешеходный маршрут. Разрывы могут быть следствием направления линий OSM или неполной разметки.",
    "surface": "К грунту относим землю, траву, песок и грязь. Тропы path и колеи track без указанного покрытия либо с unpaved считаем предположительно грунтовыми, кроме grade1. Обычные footway без покрытия оставляем. Явно обозначенные тротуары и переходы сохраняем. Грунтовый автопроезд требует готовности идти и по грунту, и по краю дороги.",
    "math": "Длина пути — среднее по доступным целям. Индекс локтя — среднее отношений пути к расстоянию по прямой. Значение 1,5 означает в среднем на 50% длиннее. Доля достижимой сети — процент длины контрольных участков соответствующей базовой сети в круге, до которых можно дойти. В знаменателе остаются и исключённые пути.",
    "compare": "Перепробег сравнивает маршрут с первым профилем для одних и тех же доступных пар. Потерю связи смотрите по доле достижимости. Для доли логарифмическая шкала применяется к недоступной части с добавкой 1 процентный пункт, для перепробега — с добавкой 10 м. Точки без доступных целей не окрашены. Цвет ограничен концами шкалы. Подсказка показывает значение ближайшей вершины.",
    "warning": "Источник — снимок OSM от 13.12.2026. Не все пути и ограничения описаны. Карта предназначена для сравнения моделей, не для навигации.",
    "archive": "Архив PedestrianIntensityApp за сентябрь 2025 года. Линии сохраняют цвета исходного PNG. Точки восстановлены по журналу. В архиве возможны непешеходные пути, сложение расстояний в пикселе и ошибки единиц. Сравнивать его с новыми профилями как изменение города во времени нельзя.",
    "hint": "Нажмите на карту, чтобы закрепить точку и сравнить профили. Повторное нажатие снимает фиксацию.",
    "credit": "Подложка · ",
    "loading": "Загрузка карты…",
    "nearest": "Ближайший узел",
    "hover": "Наведите курсор или нажмите на карту",
    "zoomIn": "Приблизить",
    "zoomOut": "Отдалить",
    "allText": "Пешеход пойдёт по тротуару, по правому краю автодорог и по грунту.",
    "roadText": "Пешеход пойдёт по тротуару и по правому краю автодорог, избегая грунта.",
    "soilText": "Пешеход пойдёт по тротуару и по грунту, избегая края автодорог.",
    "pavedText": "Пешеход пойдёт только по тротуару и другим пешеходным дорожкам.",
    "carsText": "Только правый край проезжих автодорог по направлению линии OSM. Без тротуаров, троп и отдельных пешеходных дорожек.",
    "retry": "Часть данных недоступна · повторить",
    "png": "Исходные PNG · 20 000 × 20 000",
    "journal": "Журнал · 250 285 узлов",
    "log": "Логарифмическая",
    "linear": "Линейная",
    "legend": " шкала · пределы по умолчанию. Синий — короче, красный — длиннее.",
    "oldStamp": "КАЗАНЬ · 09 / 2025",
    "m": "м",
    "extent": "В границах архива · ",
    "circle": " км · круг 1 км",
    "lengthNote": "Среднее по доступным целям. Красный — длиннее путь.",
    "elbowNote": "Путь по сети / по прямой. Чем краснее, тем больше обход.",
    "reachNote": "Доля сети первого профиля, до которой можно дойти. Красный — ниже доступность.",
    "extraNote": "Лишний путь к общим целям относительно первого профиля.",
    "originalNote": " Сохранена исходная база сравнения до изменения обочин.",
    "carsNote": "Среднее только по доступным целям. Короткий путь может означать, что участок изолирован. Проверьте долю достижимой сети.",
    "zero": "Это исходный профиль. Дополнительный путь равен нулю.",
    "unsupported": "Нужна поддержка DecompressionStream",
    "pinned": "Узел закреплён",
    "kmSuffix": " км",
    "nodes": "Достижимых узлов · ",
    "empty": "Вблизи нет узлов",
    "outside": "Точка вне сети этого профиля",
    "mSuffix": " м",
    "path": "Путь ",
    "index": " · индекс ",
    "available": "\nДоступно ",
    "detour": " · обход ",
    "none": "Нет достижимых целей",
    "guide": "Методика, метрики и графы",
    "panel": "Панель карты",
    "language": "Язык"
  },
  "en": {
    "page": "Kazan · Walking network",
    "stamp": "KAZAN · 13.12.2026",
    "heading": "Walking network",
    "fresh": "Profiles · 2026",
    "old": "Archive · 2025",
    "walk": "Where will you walk?",
    "all": "Sidewalks, roadsides and dirt paths",
    "road": "Sidewalks and roadsides",
    "soil": "Sidewalks and dirt paths",
    "paved": "Sidewalks only",
    "cars": "Roads only",
    "metric": "What to compare",
    "length": "Mean route length",
    "elbow": "Detour index",
    "reach": "Reachable share of the network",
    "extra": "Extra distance",
    "logScale": "Logarithmic scale",
    "lines": "Lines",
    "points": "Points",
    "km": "km",
    "alpha": "Opacity",
    "base": "Base map",
    "labels": "Labels",
    "city": "Whole city",
    "center": "Centre",
    "north": "Moskovsky",
    "method": "What does the map show?",
    "radius": "For each point we take the first profile’s network within a 1 km radius. Routes may leave the circle. Each destination represents a section up to 20 m long and is weighted by its length.",
    "network": "Network length within the archive bounds is based on section midpoints. Routing uses the full extract. Sidewalks include pedestrian streets, footways, crossings and stairs. A sidewalk tagged on a road is modelled 3 m from its centreline. Marked crossings connect the two sides.",
    "side": "Which side of the road?",
    "orientation": "We follow the right edge, 1.5 m to the right of the OSM line in its recorded direction. You can walk both ways along that edge. The line direction may differ from traffic flow.",
    "turns": "You can continue past a driveway or follow a bend. Where lines meet, we check street direction, name and class. You may take the adjacent branch on the right. Turning left across the carriageway or changing sides requires a marked crossing. Turns cannot be chained at a single junction. In the first two profiles the same highway=footway line tagged footway=sidewalk can continue through a shared node if the bend is at most 30° and all participating road arms are highway=service. Explicit crossing=no blocks this link. Separate sidewalk ways are never joined by this rule. Roads-only routes are unchanged, but extra distance uses the updated first profile.",
    "two": "Two profiles without roadsides",
    "original": "“Sidewalks and dirt paths” and “Sidewalks only” retain the original results. Their reachable share and extra distance use the reference network from before the roadside changes. The other three profiles use the updated network. Switching profiles keeps the pin in place.",
    "carsInfo": "Walk along road edges, including permitted courtyard drives. This excludes sidewalks, footways, trails, tracks, dirt or unpaved roads and roads closed to pedestrians or motor vehicles. Missing surface tags are accepted. A crossing links both sides at a shared node without adding a walking path. OSM line direction and missing tags can cause gaps.",
    "surface": "Dirt includes earth, grass, sand and mud. We treat path and track ways with no surface tag or with unpaved as dirt, except grade1. We keep ordinary footways without surface tags, marked sidewalks and crossings. Dirt roads require a willingness to walk both on dirt and along roadsides.",
    "math": "Mean length covers reachable destinations. The detour index averages the ratio of route length to straight-line distance for each destination. An index of 1.5 means routes are 50% longer on average. Reachable share measures the percentage of reference network length you can reach within the circle. The denominator includes excluded paths.",
    "compare": "Extra distance compares the same reachable pairs with the first profile. Check reachable share for lost connections. The logarithmic scale adds one percentage point to the unreachable share or 10 m to extra distance before taking the logarithm. Points without reachable destinations are uncoloured. Colours stop at the scale limits. The panel shows the nearest node’s value.",
    "warning": "Source: OSM extract dated 13 December 2026. Some paths and restrictions are missing. Use this map to compare models. It is unsuitable for navigation.",
    "archive": "PedestrianIntensityApp archive, September 2025. Lines retain the original PNG colours. Points were recovered from logs. The archive may include non-pedestrian routes, distances summed in a pixel and unit errors. Differences from the new profiles cannot be interpreted as changes in the city over time.",
    "hint": "Click the map to pin a point and compare profiles. Click again to release it.",
    "credit": "Base map · ",
    "loading": "Loading map…",
    "nearest": "Nearest node",
    "hover": "Hover over the map or tap it",
    "zoomIn": "Zoom in",
    "zoomOut": "Zoom out",
    "allText": "Walk on sidewalks, along the right edge of roads and on unpaved paths.",
    "roadText": "Walk on sidewalks and along the right edge of roads, avoiding dirt paths.",
    "soilText": "Walk on sidewalks and unpaved paths, avoiding roadsides.",
    "pavedText": "Walk only on sidewalks and other pedestrian paths.",
    "carsText": "Follow only the right edge of roads in the direction of the OSM line. Sidewalks, trails and separate footways are excluded.",
    "retry": "Some data could not load · retry",
    "png": "Original PNG · 20,000 × 20,000",
    "journal": "Log · 250,285 nodes",
    "log": "Logarithmic",
    "linear": "Linear",
    "legend": " scale · standard limits. Blue indicates shorter routes, red longer ones.",
    "oldStamp": "KAZAN · 09 / 2025",
    "m": "m",
    "extent": "Archive area · ",
    "circle": " km · 1 km radius",
    "lengthNote": "Average for reachable destinations. Red indicates longer routes.",
    "elbowNote": "Route length divided by straight-line distance. Redder means a larger detour.",
    "reachNote": "Share of the first profile’s network you can reach. Red indicates lower reachability.",
    "extraNote": "Extra distance to shared destinations compared with the first profile.",
    "originalNote": " Uses the reference network from before the roadside changes.",
    "carsNote": "Only reachable destinations count. A short route can indicate an isolated section. Check the reachable share.",
    "zero": "This is the reference profile. Extra distance is zero.",
    "unsupported": "Requires DecompressionStream support",
    "pinned": "Pinned node",
    "kmSuffix": " km",
    "nodes": "Reachable nodes · ",
    "empty": "No nodes nearby",
    "outside": "Point outside this profile’s network",
    "mSuffix": " m",
    "path": "Route ",
    "index": " · index ",
    "available": "\nReachable ",
    "detour": " · extra ",
    "none": "No reachable destinations",
    "guide": "Methods, metrics and graphs",
    "panel": "Map controls",
    "language": "Language"
  }
};
const languageKey='sidewalk.language';
let stored;
try{stored=localStorage.getItem(languageKey)}catch{}
let lang=[params.get('lang'),stored,'tt'].find(k=>Object.hasOwn(messages,k));
let ui=messages[lang];
function translate(){
 document.documentElement.lang=lang;
 $('language').value=lang;
 $('language').setAttribute('aria-label',ui.language);
 $('fold').setAttribute('aria-label',ui.panel);
 document.querySelectorAll('[data-text]').forEach(el=>el.textContent=ui[el.dataset.text]);
}
translate();
const S=55.5569494,W=48.7235616,N=55.9538704,E=49.4521040;
const map=L.map('map',{minZoom:9,maxZoom:19,zoomControl:false,maxBounds:[[55.39,48.38],[56.18,49.82]],maxBoundsViscosity:1});
map.attributionControl.setPrefix('<a href="https://leafletjs.com">Leaflet</a>');
map.attributionControl.addAttribution('<a href="https://www.openstreetmap.org/copyright">© OpenStreetMap contributors</a>');
L.control.zoom({position:'topright',zoomInTitle:ui.zoomIn,zoomOutTitle:ui.zoomOut}).addTo(map);
const scale=L.control.scale({imperial:false,position:'bottomleft'});
scale._updateMetric=function(max){
 const m=this._getRoundNum(max);
 this._updateScale(this._mScale,m<1000?fmt(m)+ui.mSuffix:fmt(m/1000)+ui.kmSuffix,m/max);
};
const mobile=()=>innerWidth<=720,locations={archive:[55.792,49.13,innerWidth<=720?10:11],center:[55.791,49.12,15],north:[55.827,49.081,15]};
function go(k){
 if(k==='city')map.fitBounds([[S,W],[N,E]],{paddingTopLeft:mobile()?[12,80]:[350,30],paddingBottomRight:[15,35],animate:false});
 else {const [lat,lon,z]=locations[k];map.setView([lat,lon],z,{animate:false});if(!mobile())map.panBy([-145,0],{animate:false})}
}
function fold(hide){$('panel').hidden=hide;$('fold').textContent=hide?'+':'−';$('fold').setAttribute('aria-expanded',String(!hide))}
$('fold').onclick=()=>fold(!$('panel').hidden);fold(mobile());
document.querySelectorAll('[data-place]').forEach(b=>b.onclick=()=>{go(b.dataset.place);if(mobile())fold(true)});
const pos=(params.get('view')||'').split(',').map(Number);
if(pos.length===3&&pos[0]>=55.39&&pos[0]<=56.18&&pos[1]>=48.38&&pos[1]<=49.82&&pos[2]>=9&&pos[2]<=19)map.setView(pos.slice(0,2),Math.round(pos[2]));else go('archive');
const NAME=['linear','log','dots','dotslog'];
let mode=NAME.includes(params.get('mode'))?params.get('mode'):'log',overlay,base,canvasLabels,placeCount,houseCount,labelsShown,roads=[],addresses=[],busy=0,failed=false;
const preserved=p=>p===2||p===3;
const profiles=['all','road','soil','paved','cars'],metrics=['length','elbow','reach','extra'];
const descriptions=()=>[ui.allText,ui.roadText,ui.soilText,ui.pavedText,ui.carsText];
let legacy=params.get('walk')==='archive'||!params.has('walk')&&params.has('mode');
if(params.get('walk')==='cars'&&!params.has('metric'))$('metric').value='reach';
if(profiles.includes(params.get('walk')))$('walk').value=params.get('walk');
if(metrics.includes(params.get('metric')))$('metric').value=params.get('metric');
const profile=()=>$('walk').selectedIndex,metric=()=>$('metric').selectedIndex;
let fixed=false,serial=0,timer,current;
const fmt=n=>n.toLocaleString(lang==='en'?'en-GB':'ru-RU',{maximumFractionDigits:3});
scale.addTo(map);
function save(){
 const p=map.getCenter();history.replaceState(null,'','?lang='+lang+'&walk='+(legacy?'archive':$('walk').value)+'&metric='+$('metric').value+'&mode='+mode+'&view='+p.lat.toFixed(6)+','+p.lng.toFixed(6)+','+map.getZoom()+'&alpha='+$('alpha').value+'&base='+Number($('under').checked)+'&names='+Number($('labels').checked)+(fixed&&current?'&pin='+current.lat.toFixed(7)+','+current.lon.toFixed(7):''));
 $('guideLink').href='methods.html'+location.search;
}
function status(){ $('status').textContent=failed?ui.retry:busy?ui.loading:'' }
$('status').onclick=()=>{if(failed)location.reload()};
async function read(url){
 busy++;status();
 try{for(let i=0;i<3;i++)try{let r=await fetch(url);if(!r.ok)throw Error(url+' '+r.status);return await r.arrayBuffer()}catch(e){if(i===2)throw e;await new Promise(r=>setTimeout(r,350*(i+1)))}}
 finally{busy--;status()}
}
async function unpack(buf,fmt='gzip'){
 const stream=new Blob([buf]).stream().pipeThrough(new DecompressionStream(fmt));
 return new Uint8Array(await new Response(stream).arrayBuffer());
}
function report(e){console.error(e);failed=true;status()}
const packs=new Map(),indexes=new Map(),hoverCache=new Map();
function memo(cache,key,n,create){
 if(cache.has(key)){const p=cache.get(key);cache.delete(key);cache.set(key,p);return p}
 const p=create().catch(e=>{cache.delete(key);throw e});cache.set(key,p);
 if(cache.size>n)cache.delete(cache.keys().next().value);return p;
}
function index(name){
 return memo(indexes,name,8,async()=>JSON.parse(decoder.decode(await read(name+'.json'))));
}
async function block(name,entry,cache,limit){
 const [id,start,size]=entry,url=name+id+'.bin';
 const bytes=await memo(cache,url,limit,()=>read(url));
 return new Uint8Array(bytes,start,size);
}
function tile(n=256){let c=document.createElement('canvas');c.width=c.height=n;return c}
const opts={minZoom:9,maxZoom:19,noWrap:true,updateWhenIdle:true,keepBuffer:1};
const TRANSPARENT='data:image/gif;base64,R0lGODlhAQABAAD/ACwAAAAAAQABAAACADs=';
function pngLayer(kind){
 const m=metric(),p=profile(),old=legacy;
 const name=old?'xyz-'+kind:(preserved(p)?'w6':'w10')+p+(kind.startsWith('dots')?'p':'l')+(p===0&&m===3?0:m)+'-';
 const headerId=m*2+Number(kind.endsWith('log'));
 const layer=new (L.GridLayer.extend({createTile(c,done){
   const img=document.createElement('img');img.alt='';img.decoding='async';img.className='atlas';
   let url;
   function release(){if(url){URL.revokeObjectURL(url);url=null}}
   img.onload=()=>{release();done(null,img)};
   img.onerror=()=>{release();const e=Error('PNG '+name);report(e);done(e,img)};
   (async()=>{
    const idx=await index(name),entry=idx[c.z+'/'+c.x+'/'+c.y];
    if(!entry||overlay!==this){img.src=TRANSPARENT;return}
    const bytes=await block(name,entry,packs,10);
    if(overlay!==this){img.src=TRANSPARENT;return}
    let parts=[bytes];
    if(!old){
     const palette=await memo(packs,'w10palette.bin',10,()=>read('w10palette.bin'));
     if(overlay!==this){img.src=TRANSPARENT;return}
     const len=palette.byteLength/8;
     const header=new Uint8Array(palette,len*headerId,len);
     parts=[p===0&&m===3?await memo(packs,'w10zero.bin',10,()=>read('w10zero.bin')):header,bytes];
    }
    url=URL.createObjectURL(new Blob(parts,{type:'image/png'}));img.src=url;
   })().catch(e=>{report(e);done(e,img)});
   return img;
 }}))({...opts,tileSize:512,maxNativeZoom:16,zIndex:320,bounds:old?[[S,W],[N,E]]:[[55.39,48.38],[56.18,49.82]]});
 return layer;
}
function opacity(){const a=$('alpha').value;$('pct').textContent=a+'%';overlay?.setOpacity(a/100);save()}
function select(kind){
 if(overlay)overlay.remove();mode=kind;
 const log=kind==='log'||kind==='dotslog';
 const tab=kind.startsWith('dots')?'points':'lines';
 document.querySelectorAll('[data-id]').forEach(b=>b.setAttribute('aria-pressed',String(tab===b.dataset.id)));
 lastLog=log;
 $('logScale').checked=log;
 legend(log,tab);
 overlay=pngLayer(kind);
 overlay.addTo(map);opacity();
}
function legend(log,tab){
 $('source').textContent=tab==='lines'?ui.png:ui.journal;
 $('ticks').innerHTML=(log?['0,3','0,53','0,95','1,69','3']:['0,3','0,98','1,65','2,33','3']).map(n=>'<span>'+fmt(Number(n.replace(',','.')))+'</span>').join('');
 $('note').textContent=(log?ui.log:ui.linear)+ui.legend;
 $('fresh').setAttribute('aria-pressed',String(!legacy));$('old').setAttribute('aria-pressed',String(legacy));
 $('choices').hidden=$('method').hidden=legacy;$('archiveInfo').hidden=!legacy;
 $('stamp').textContent=legacy?ui.oldStamp:ui.stamp;
 $('what').textContent=legacy?ui.length:$('metric').selectedOptions[0].textContent;
 $('unit').textContent=legacy?ui.km:[ui.km,'×','%',ui.m][metric()];
 if(!legacy){
  const p=profile(),m=metric();
  $('who').textContent=descriptions()[p];
  $('source').textContent=ui.extent+fmt([7714,6190,2910,1450,4550][p])+ui.circle;
  const lo=[.3,1,0,0][m],hi=[3,5,100,1000][m],offset=[0,0,1,10][m];
  const ticks=Array.from({length:5},(_,i)=>{
   const a=i/4,v=log?(lo+offset)*((hi+offset)/(lo+offset))**a-offset:lo+(hi-lo)*a;
   return fmt(Number((m===2?100-v:v).toFixed(m===3?0:m===2?1:2)));
  });
  $('ticks').innerHTML=ticks.map(n=>'<span>'+n+'</span>').join('');
  $('note').textContent=[ui.lengthNote,ui.elbowNote,ui.reachNote,ui.extraNote][m];
  if(preserved(p)&&(m===2||m===3))$('note').textContent+=ui.originalNote;
  if(p===4&&m===0)$('note').textContent=ui.carsNote;
  if(p===0&&m===3)$('note').textContent=ui.zero;
 }
}
let lastLog=true;
function paired(lines){return lines?(lastLog?'log':'linear'):(lastLog?'dotslog':'dots')}
$('logScale').onchange=()=>{lastLog=$('logScale').checked;select(paired(!mode.startsWith('dots')))};
document.querySelectorAll('[data-id]').forEach(b=>b.onclick=()=>{
 select(paired(b.dataset.id==='lines'));
});
$('alpha').value=params.get('alpha')||100;$('alpha').oninput=opacity;
$('under').checked=params.get('base')==='1';$('labels').checked=params.get('names')==='1';
const backdrop='../';
const asset=async name=>unpack(await read(backdrop+name+'.bin'));
let baseTask,labelTask,pathTask,addressTask,groups;
async function loadBase(){
 groups=baseFeatures(await asset('base-51ebb071-92e9-3ead-abe0-7ef3da04fcaf'));
 base=new (L.GridLayer.extend({createTile(c){const t=tile();paintBase(t,c,groups);return t}}))({...opts,zIndex:1});
 if($('under').checked)base.addTo(map);
 details();
}
async function loadLabels(){
 const extra=JSON.parse(decoder.decode(await asset('metrics-b7b9c6f6-a646-3152-8fe3-341b949c753c')));
 roads=extra.streets.map(decorate).sort((a,b)=>a.rank-b.rank);
 const pane=map.createPane('letters');pane.style.zIndex=430;pane.style.pointerEvents='none';
 canvasLabels=L.DomUtil.create('canvas','leaflet-zoom-hide',pane);canvasLabels.hidden=!$('labels').checked;
 details();
}
function details(){
 const zoom=map.getZoom();
 if(base&&$('under').checked&&zoom>=15&&!pathTask)pathTask=asset('paths-027ee3f8-d61c-35fa-8304-d042265fbec5').then(b=>{groups[5]=baseFeatures(b)[5];if(map.hasLayer(base))base.redraw()}).catch(report);
 if(canvasLabels&&$('labels').checked){
  paintLabels();
  if(zoom>=16&&!addressTask)addressTask=asset('addresses-721930c3-4c46-330a-80d4-c772ffc7f055').then(b=>{addresses=JSON.parse(decoder.decode(b));paintLabels()}).catch(report)
 }
}
function toggles(){
 const visible=$('under').checked;
 $('map').classList.toggle('black',!visible);
 if(base){if(visible)base.addTo(map);else base.remove()}
 if(visible&&!baseTask)baseTask=loadBase().catch(report);
 if($('labels').checked&&!labelTask)labelTask=loadLabels().catch(report);
 if(canvasLabels)canvasLabels.hidden=!$('labels').checked;
 details();save();
}
if(!window.DecompressionStream){
 for(const key of ['under','labels']){$(key).checked=false;$(key).disabled=true;$(key).parentElement.title=ui.unsupported}
}
$('under').onchange=$('labels').onchange=toggles;
map.on('moveend resize',()=>{details();save()});
function refresh(reset=false){
 serial++;clearTimeout(timer);
 if(reset){fixed=false;current=null}
 
 select(mode);probe(current);
 if(!legacy&&current&&current.restored!==preserved(profile())){
   const prev=current,ticket=serial;
   nearest(L.latLng(prev.lat,prev.lon),ticket,true).then(hit=>{
    if(ticket!==serial)return;
    if(hit){prev.vals=prev.vals.map((v,i)=>preserved(i)===hit.restored?hit.vals[i]:v);probe(prev)}
   }).catch(report)
 }
}
$('old').onclick=()=>{legacy=true;refresh(true)};
$('fresh').onclick=()=>{legacy=false;refresh(true)};
$('walk').onchange=()=>refresh();
$('metric').onchange=()=>refresh();

const marker=L.circleMarker([0,0],{radius:6,fillColor:'#fff',fillOpacity:.85,color:'#112930',weight:2,interactive:false});
async function nearest(ll,request,match=false){
 const z=map.getZoom(),{x,y}=map.project(ll,19),r=match?1.5:18*2**(19-z);
 const old=legacy,selected=profile(),restored=preserved(selected);
 const name=old?'hover-':restored?'w6h-':'w10h-',idx=await index(name);
 const fields=restored?[0,1,2,3]:[0,1,4],stride=8+fields.length*8;
 let best=r*r,p;const work=[];
 for(let i=Math.floor((x-r)/4096);i<=Math.floor((x+r)/4096);i++)for(let j=Math.floor((y-r)/4096);j<=Math.floor((y+r)/4096);j++){
  const entry=idx[i+'/'+j];if(!entry)continue;
  const dx=Math.max(0,Math.abs(x-(i+.5)*4096)-2048),dy=Math.max(0,Math.abs(y-(j+.5)*4096)-2048);
  if(dx*dx+dy*dy<best)work.push([dx*dx+dy*dy,entry,i,j])
 }
 work.sort((a,b)=>a[0]-b[0]);
 for(const [min,entry,i,j] of work){
  if(request!==serial||min>=best)break;
  const bytes=await block(name,entry,hoverCache,6);
  const v=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
  if(!old){
   for(let k=0;k<v.byteLength;k+=stride){
    const px=i*4096+v.getUint16(k),py=j*4096+v.getUint16(k+2),d=(px-x)**2+(py-y)**2;
    if(d>=best||v.getUint16(k+8+8*fields.indexOf(selected))===65535)continue;
    best=d;
    const vals=profiles.map((_,q)=>{
     if(restored!==preserved(q))return null;
     const h=k+8+fields.indexOf(q)*8,c=v.getUint16(h);
     return c===65535?null:[v.getUint16(h+2)/1000,ratio(v.getUint16(h+4)),c===65534?null:c/100,v.getUint16(h+6)];
    });
    p={px,py,vals,restored,total:v.getUint32(k+4)};
   }
   continue;
  }
  for(let k=0;k<v.byteLength;k+=16){
   const px=v.getInt32(k),py=v.getInt32(k+4),d=(px-x)**2+(py-y)**2;
   if(d<best){best=d;p={px,py,count:v.getInt32(k+8),value:v.getInt32(k+12)/1000}}
  }
 }
 if(p){const at=map.unproject([p.px,p.py],19);p.lat=at.lat;p.lon=at.lng}
 return p;
}
function ratio(code){return code<60000?code/1000:60+(code-60000)/10}
function probe(p){
 current=p;
 $('title').textContent=fixed?ui.pinned:ui.nearest;
 $('value').textContent=p&&p.count?fmt(p.value)+ui.kmSuffix:'—';
 $('counts').textContent=legacy&&p?ui.nodes+fmt(p.count):ui.empty;
 if(!legacy){
  const vals=p?.vals[profile()],m=metric();
  $('value').textContent='—';
  $('counts').textContent=p?ui.outside:ui.hover;
  if(vals){
   const [km,k,c,extra]=vals;
   const labels=[fmt(km)+ui.kmSuffix,fmt(k)+' ×',c==null?'—':fmt(c)+' %','+'+fmt(extra)+ui.mSuffix];
   $('value').textContent=km||m===2?labels[m]:'—';
   $('counts').textContent=km?ui.path+labels[0]+ui.index+fmt(k)+ui.available+labels[2]+ui.detour+labels[3]:ui.none;
  }
 }
 $('coords').textContent=p?p.lat.toFixed(6)+', '+p.lon.toFixed(6):'';
 if(p)marker.setLatLng([p.lat,p.lon]).addTo(map);else marker.remove();
}
function lookup(ll,pin){
 const request=++serial;clearTimeout(timer);
 timer=setTimeout(async()=>{
  try{const p=await nearest(ll,request);if(request===serial){fixed=pin&&!!p;probe(p);if(pin)save()}}
  catch(e){if(request===serial){fixed=false;report(e)}}
 },pin?0:55);
}
map.on('mousemove',e=>{if(!fixed)lookup(e.latlng,false)});
map.on('click',e=>{if(fixed){fixed=false;serial++;clearTimeout(timer);probe(null);save()}else{fixed=true;lookup(e.latlng,true)}});
map.on('movestart',()=>{if(!fixed){serial++;clearTimeout(timer);probe(null)}});

$('language').onchange=()=>{
 lang=$('language').value;
 ui=messages[lang];
 try{localStorage.setItem(languageKey,lang)}catch{}
 translate();
 for(const [dir,title] of [['in',ui.zoomIn],['out',ui.zoomOut]]){
  const button=document.querySelector('.leaflet-control-zoom-'+dir);
  button.title=title;
  button.setAttribute('aria-label',title);
 }
 if($('under').disabled)for(const key of ['under','labels'])$(key).parentElement.title=ui.unsupported;
 scale._update();
 legend(lastLog,mode.startsWith('dots')?'points':'lines');
 probe(current);status();details();save();
};
refresh(true);toggles();
const pin=(params.get('pin')||'').split(',').map(Number);
if(pin.length===2&&pin[0]>=55.39&&pin[0]<=56.18&&pin[1]>=48.38&&pin[1]<=49.82){
 fixed=true;lookup(L.latLng(pin[0],pin[1]),true)
}
