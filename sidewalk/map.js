'use strict';
const $=id=>document.getElementById(id),params=new URLSearchParams(location.search),decoder=new TextDecoder();
const messages={
  "tt": {
    "page": "Казан һәм тирә-ягы · Җәяү һәм автомобильдә",
    "stamp": "КАЗАН · 17.12.2026",
    "heading": "Җәяү һәм автомобильдә",
    "fresh": "Профильләр · 2026",
    "old": "Архив · 2025",
    "walk": "Ничек барабыз?",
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
    "city": "Бөтен карта",
    "center": "Үзәк",
    "north": "Мәскәү районы",
    "method": "Карта нәрсә күрсәтә?",
    "radius": "1 км радиуслы түгәрәктә төп челтәр кисемтәләрен алабыз. Дүрт җәяүле профиле өчен дә нигез уртак — тулы җәяүле челтәре. Автомобиль өчен үз челтәре бар. Маршрут түгәрәктән чыга ала. Һәр максат 20 метрга кадәр юлны күрсәтә, авырлыгы кисемтә озынлыгына тигез.",
    "network": "Карта 2025 елгы архив чикләрендә Казанны, Югары Осланны һәм башка торак пунктларны үз эченә ала. Кырыйда кайбер юллар карта чигендә өзелә, бу исәпләүгә тәэсир итә. Җәяүле урамнары, сукмаклар, кичүләр һәм баскычлар тротуарга керә. Тротуар юл тегында күрсәтелсә, аны юл күчәреннән 3 м ераклыкта төзибез.",
    "side": "Маршрут кайдан уза?",
    "orientation": "Ике яклы юлда маршрут күчәр буйлап уза. Гадәти берьяклы урамда күчәрдән ике якка да 1,5 м чигенәбез. Төп юлдан төшү урыннарында, боҗраларда, тиз йөрешле һәм хәрәкәт юнәлешләре аерылган юлларда машиналар барган якка карап уң кырыйны гына алабыз. oneway=-1 булса, юнәлеш кирегә үзгәрә. Һәр кырыйдан ике якка да җәяү йөреп була.",
    "turns": "Берьяклы юлның бер кырыеннан икенчесенә билгеләнгән кичү аша чыгарга мөмкин. Мәгълүматта киртәләр күрсәтелмәсә, модель картада булган кичүгә 15 метрга кадәр юл өсти ала. Мондый юлларны урында тикшерергә кирәк.",
    "two": "Җирле урамнар һәм юллар",
    "original": "Җәяүлеләрнең дүрт профилендә дә ике яклы service, residential һәм living_street юллары җәяүлеләр һәм автомобильләр өчен уртак урын дип санала. Бу — модель фаразы. «Тротуар гына» режимында да урында аерым тротуар булмаска мөмкин. Керү чикләүләре саклана.",
    "carsInfo": "Маршрут автомобиль юлларының, шул исәптән керергә рөхсәт ителгән ишегалды юлларының күчәре буйлап уза. Гадәти урамда ике якка да йөреп була. Берьяклы хәрәкәт, боҗралар һәм бер арадаш төенле борылыш чикләүләре исәпкә алына. Юл кырые һәм җәяүле кичүе маршрутка тәэсир итми. Вакытка бәйле һәм берничә төен аша узган чикләүләр модельгә керми.",
    "surface": "Грунт яки unpaved дип билгеләнгән юллар грунтлы профильләргә керә. Өслеге билгесез җирле юлны гадәти җәяүле юлы кебек исәплибез. Өслеге билгесез path һәм track юлларын, grade1 булмаса, грунт дип саныйбыз. Калган автомобиль юллары юл кырые булган профильләргә керә.",
    "math": "Юл озынлыгы — барып җитеп булган максатларга кадәр уртача юл. Терсәк индексы — юл озынлыгының туры арага чагыштырмаларының уртачасы. 1,5 булса, юл уртача 50 % ка озынрак. Барып җитәрлек өлеш төп челтәр озынлыгыннан процентларда бирелә. Барып җитеп булмый торган кисемтәләр дә гомуми озынлыкка керә.",
    "compare": "Өстәмә юл озынлыгын исәпләгәндә юлны туры ара белән чагыштырабыз. Югалтуларны исәпләгәндә җәяүлеләр өчен тулы челтәрне, автомобильләр өчен берьяклы хәрәкәт һәм борылыш чикләүләре булмаган шул ук юлларны нигез итеп алабыз. Ике очракта да барып җитеп булган максатлар гына исәпкә алына. Тамганы куйсагыз, терсәк индексы картасында катлам куелыгы челтәрнең барып җитәрлек өлешенә бәйле була. «Нәрсәне чагыштырабыз?» исемлегеннән бу өлешнең аерым картасын да сайлап була. Анда 0 % кызыл төс белән күрсәтелә. Түгәрәктә максатлар булмаса, өлеш исәпләнми.",
    "warning": "Чыганак — 17.12.2026 көнендәге OSM мәгълүматы. Бөтен юллар һәм чикләүләр дә күрсәтелмәгән. Карта модельләрне чагыштыру өчен төзелгән. Аны юл күрсәткеч итеп кулланмагыз.",
    "archive": "PedestrianIntensityApp архивы, 2025 елның сентябре. Сызыкларның төсләре баштагы PNG файлындагыча калды. Нокталар журналдан торгызылды. Архивта җәяүлеләргә ярамаган юллар, бер пиксельдә кушылган аралар һәм үлчәү берәмлекләрендә хаталар булырга мөмкин. Яңа профильләр белән аерма шәһәрнең вакыт узу белән ничек үзгәргәнен күрсәтми.",
    "hint": "Ноктаны беркетеп, профильләрне чагыштыру өчен картага басыгыз. Башка урынга басып яңа нокта сайлагыз; беркетелгән билгегә бассаң, ул ычкына.",
    "credit": "Нигез картасы · ",
    "loading": "Карта йөкләнә…",
    "nearest": "Иң якын төен",
    "hover": "Курсорны картага китерегез яки картага басыгыз",
    "zoomIn": "Якынайту",
    "zoomOut": "Ерагайту",
    "allText": "Тротуарлар, җирле юллар, грунт юллар һәм юл кырыйлары. Гадәти берьяклы урамның ике ягыннан да җәяү йөреп була.",
    "roadText": "Тротуарлар, җирле юллар һәм юл кырыйлары, грунт юлларсыз. Гадәти берьяклы урамның ике ягын да исәпкә алабыз.",
    "soilText": "Тротуарлар, грунт юллар һәм ике яклы җирле юллар. Башка юлларның кырыйлары исәпкә алынмый.",
    "pavedText": "Бу профильдә грунт дип билгеләнмәгән ике яклы җирле юллар һәм торак урамнары да тротуарга тиңләнә.",
    "carsText": "Автомобиль юл күчәре буйлап хәрәкәт юнәлешен һәм борылыш чикләүләрен исәпкә алып бара.",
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
    "reachNote": "1 км радиуслы түгәрәктәге төп челтәрнең барып җитәрлек өлеше. Кызыл төс өлешнең азрак булуын күрсәтә.",
    "extraNote": "Барып җитеп булган һәр максатка юл туры арадан уртача ничә метрга озынрак.",
    "carsNote": "Уртача озынлык барып җитәрлек нокталар өчен генә исәпләнә. Юл кыска булса, бу урынның челтәрдән өзелгән булуы мөмкин. Барып җитәрлек өлешне тикшерегез.",
    "zero": "Бу тулы җәяүлеләр челтәре. Аны үзе белән чагыштырганда югалтулар 0 м була. Туры ара белән чагыштыру өчен «Өстәмә юл озынлыгы»н сайлагыз.",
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
    "detour": " · туры арадан артык ",
    "none": "Барып җитәрлек нокталар юк",
    "guide": "Исәпләү ысулы, күрсәткечләр һәм графлар",
    "panel": "Карта белән идарә итү",
    "language": "Тел",
    "reachToggle": "Челтәрнең барып җитәрлек өлешен күрсәтү",
    "carsElbow": "Автомобиль юлы озынлыгының туры арага уртача чагыштырмасы. Кызылрак төс озынрак әйләнечне күрсәтә.",
    "restricted": "Ябык сәнәгать зоналары",
    "restrictedTitle": "Керү чикләнгән",
    "restrictedPin": "Беркетелде · керү чикләнгән",
    "restrictedName": "Сәнәгать зонасы",
    "explicitAccess": "OSM мәгълүматы буенча керү чикләнгән.",
    "fencedAccess": "OSM картасында койма һәм керү чикләве күрсәтелгән.",
    "restrictedNote": "Барып җитәрлек өлешне исәпләгәндә эчке юлларны исәпкә алмыйбыз.",
    "restrictedInfo": "Соргылт шәмәхә белән модель буенча керү чикләнгән сәнәгать зоналары күрсәтелә. Ябык юллар маршрутларга да, түгәрәктәге челтәрнең гомуми озынлыгына да керми. Һәркем үтә алган юллар саклана. Тамга фәкать буяуны күрсәтә яки яшерә.",
    "uslon": "Югары Ослан",
    "fadeNote": "Төс терсәк индексын күрсәтә. Челтәрнең барып җитәрлек өлеше кимегән саен, катлам үтә күренмәлерәк була.",
    "fadeHint": "Терсәк индексын төс белән, челтәрнең барып җитәрлек өлешен катлам куелыгы белән күрсәтергә",
    "penalty": "Чикләүләр аркасында югалтулар",
    "penaltyNote": "Шул ук максатларга тулы җәяүлеләр челтәрендәге юлга караганда ничә метрга күбрәк барырга кирәк.",
    "carsPenalty": "Шул ук юлларда берьяклы хәрәкәт һәм борылыш чикләүләре аркасында өстәлгән метрлар.",
    "losses": " · югалтулар "
  },
  "ru": {
    "page": "Казань и окрестности · Пешком и на автомобиле",
    "stamp": "КАЗАНЬ · 17.12.2026",
    "heading": "Пешком и на автомобиле",
    "fresh": "Профили · 2026",
    "old": "Архив · 2025",
    "walk": "Как передвигаемся",
    "all": "Тротуар, край дороги и грунт",
    "road": "Тротуар и край дороги",
    "soil": "Тротуар и грунт",
    "paved": "Только тротуар",
    "cars": "Только автомобильные дороги",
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
    "city": "Вся карта",
    "center": "Центр",
    "north": "Московский",
    "method": "Что показывает карта",
    "radius": "В круге радиусом 1 км берём участки базовой сети. У четырёх пешеходных профилей общая база — полный пешеходный граф. У автомобиля своя сеть. Маршрут может выходить за круг. Каждая цель представляет до 20 м пути, её вес равен длине участка.",
    "network": "В прямоугольник архива 2025 года входят Казань, Верхний Услон и другие соседние поселения. У границ часть путей обрывается, поэтому результаты у края карты могут отличаться от расчёта с полным продолжением дорог. К тротуарам отнесены пешеходные улицы, дорожки, переходы и лестницы. Для тротуара, заданного тегом вдоль проезжей части, строим линию в 3 м от оси.",
    "side": "Где проходит маршрут",
    "orientation": "На двусторонней дороге маршрут идёт по оси. Для обычной односторонней улицы моделируем два края в 1,5 м от оси. На съездах, кольцах, скоростных и разделённых дорогах берём только правый край по ходу машин, включая обратное направление при oneway=-1. По каждому краю пешком можно идти в обе стороны.",
    "turns": "Перейти с одного края односторонней дороги на другой можно по отмеченному переходу. К уже нанесённому переходу модель может достроить подход до 15 м, если в данных нет препятствий. Такие подходы требуют проверки на месте.",
    "two": "Местные улицы и проезды",
    "original": "Во всех четырёх пешеходных профилях двусторонние service, residential и living_street считаем общим пространством для пешехода и автомобиля. Это допущение модели. Даже в режиме «Только тротуар» отдельного тротуара на месте может не быть. Ограничения доступа сохраняются.",
    "carsInfo": "Маршрут проходит по осям автодорог, включая разрешённые дворовые проезды. Обычная улица двусторонняя. Учитываем одностороннее движение, кольца и ограничения поворота с одним промежуточным узлом. Сторона обочины и наличие зебры не влияют на маршрут. Условия по времени и сложные ограничения через несколько узлов не моделируются.",
    "surface": "Грунт и unpaved на проездах учитываются в профилях с грунтом. Без сведений о покрытии местный проезд считаем проходимым как обычную дорожку. Для path и track без покрытия предполагаем грунт, кроме grade1. У остальных автодорог действуют профили с обочинами.",
    "math": "Длина пути — среднее по достижимым целям. Индекс локтя — среднее отношений пути к расстоянию по прямой. При 1,5 путь в среднем на 50 % длиннее. Доля достижимой сети показывает процент длины базовой сети, до которого можно добраться. Недостижимые цели остаются в знаменателе.",
    "compare": "Перепробег показывает лишние метры относительно прямой. Потери показывают прибавку относительно полной сети для пешеходов или тех же дорог без односторонности и запретов поворота для автомобилей. В обоих случаях берём только достижимые цели. Галочка включает индекс локтя с непрозрачностью по доле достижимой сети. Для отдельной карты этой доли выберите её в списке «Что сравниваем». На ней 0 % обозначены красным. Если целей в круге нет, доля не определена.",
    "warning": "Источник — снимок OSM от 17.12.2026. Часть путей и ограничений может отсутствовать. Карта предназначена для сравнения моделей. Не используйте её для навигации.",
    "archive": "Архив PedestrianIntensityApp за сентябрь 2025 года. Линии сохраняют цвета исходного PNG. Точки восстановлены по журналу. В архиве возможны непешеходные пути, сложение расстояний в пикселе и ошибки единиц. Сравнивать его с новыми профилями как изменение города во времени нельзя.",
    "hint": "Нажмите на карту, чтобы закрепить точку и сравнить профили. Нажмите в другом месте, чтобы выбрать новую точку, или на закреплённый маркер, чтобы снять выделение.",
    "credit": "Подложка · ",
    "loading": "Загрузка карты…",
    "nearest": "Ближайший узел",
    "hover": "Наведите курсор или нажмите на карту",
    "zoomIn": "Приблизить",
    "zoomOut": "Отдалить",
    "allText": "Тротуары, местные проезды, грунт и обочины. На обычных односторонних улицах можно идти по обеим сторонам.",
    "roadText": "Тротуары, местные проезды и обочины без грунта. На обычных односторонних улицах учитываем обе стороны.",
    "soilText": "Тротуары, грунтовые пути и двусторонние местные проезды. Без обочин остальных дорог.",
    "pavedText": "Здесь к тротуару приравнены двусторонние местные проезды и жилые улицы без явной отметки грунта.",
    "carsText": "Автомобиль едет по оси дороги с учётом направления движения и ограничений поворотов.",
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
    "reachNote": "Процент длины базовой сети в круге 1 км, до которой можно добраться. Красный — ниже доля.",
    "extraNote": "На сколько метров путь по сети в среднем длиннее прямой до каждой достижимой цели.",
    "carsNote": "Среднее только по доступным целям. Короткий путь может означать, что участок изолирован. Проверьте долю достижимой сети.",
    "zero": "Это полный пешеходный профиль. Потери относительно него самого равны 0 м. Выберите «Дополнительный перепробег» для сравнения с прямой.",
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
    "detour": " · сверх прямой ",
    "none": "Нет достижимых целей",
    "guide": "Методика, метрики и графы",
    "panel": "Панель карты",
    "language": "Язык",
    "reachToggle": "Показать долю достижимой сети",
    "carsElbow": "Среднее отношение пути на автомобиле к расстоянию по прямой. Красный — больше объезд.",
    "restricted": "Закрытые промзоны",
    "restrictedTitle": "Доступ ограничен",
    "restrictedPin": "Закреплено · доступ ограничен",
    "restrictedName": "Промышленная зона",
    "explicitAccess": "В OSM отмечен ограниченный доступ.",
    "fencedAccess": "В OSM есть ограда и ограничение на входе.",
    "restrictedNote": "Внутренние пути исключены из расчёта достижимости.",
    "restrictedInfo": "Серо-фиолетовая заливка обозначает промзоны, где модель предполагает ограниченный доступ. Закрытые пути исключены из маршрутов и общей длины сети в круге. Общедоступные сквозные пути сохранены. Переключатель меняет только видимость заливки.",
    "uslon": "Верхний Услон",
    "fadeNote": "Цвет показывает индекс локтя. Чем меньше доля достижимой сети, тем прозрачнее слой.",
    "fadeHint": "Показать индекс локтя цветом, а долю достижимой сети — непрозрачностью",
    "penalty": "Потери из-за ограничений",
    "penaltyNote": "Лишние метры относительно полного пешеходного профиля до тех же достижимых целей.",
    "carsPenalty": "Лишние метры из-за одностороннего движения и ограничений поворота на тех же дорогах.",
    "losses": " · потери "
  },
  "en": {
    "page": "Kazan and surroundings · Walking and driving",
    "stamp": "KAZAN · 17.12.2026",
    "heading": "Walking and driving",
    "fresh": "Profiles · 2026",
    "old": "Archive · 2025",
    "walk": "Travel profile",
    "all": "Sidewalks, roadsides and dirt paths",
    "road": "Sidewalks and roadsides",
    "soil": "Sidewalks and dirt paths",
    "paved": "Sidewalks only",
    "cars": "Motor roads only",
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
    "city": "Whole map",
    "center": "Centre",
    "north": "Moskovsky",
    "method": "What does the map show?",
    "radius": "Targets cover the reference network within 1 km. All four pedestrian profiles share the full walking network as a reference. Driving has its own network. Routes may leave the circle. Targets represent up to 20 m each and are weighted by section length.",
    "network": "The 2025 archive bounds include Kazan, Verkhny Uslon and other nearby settlements. Routes stop at the boundary, which can affect results near the edges. Sidewalks include pedestrian streets, walking paths, crossings and steps. A sidewalk tagged along a carriageway is modelled 3 m from the centre line.",
    "side": "Where does the route run?",
    "orientation": "Two-way streets follow their centre line. On ordinary one-way streets we model both verges, 1.5 m from the centre line. Ramps, roundabouts, expressways and divided carriageways use only the right verge in the direction of traffic, reversed for oneway=-1. Each verge is walkable both ways.",
    "turns": "Switching sides of a one-way street requires a mapped crossing. Where the data show no obstacles, the model may infer a link of up to 15 m to an existing crossing. These links need field verification.",
    "two": "Local streets and access roads",
    "original": "All four walking profiles treat two-way service, residential and living_street roads as shared space. This is a modelling assumption. A separate sidewalk may be absent even in the sidewalks-only profile. Access restrictions still apply.",
    "carsInfo": "Cars travel on road centre lines, including permitted service roads. Ordinary streets are two-way. We model one-way roads, roundabouts and turn restrictions via one node. Verges and pedestrian crossings do not constrain driving. Time conditions and multi-node restrictions are outside the model.",
    "surface": "Soft or unpaved access roads require a profile with ground paths. A local street with unknown surface is treated like an ordinary footway. Untagged paths and tracks count as unpaved unless grade1. Other motor roads require a profile with roadsides.",
    "math": "Mean length averages routes to reachable targets. The elbow index averages the ratio of route length to straight-line distance for each target. A value of 1.5 means 50% longer on average. Reach is the percentage of reference network length accessible from the origin. Unreachable targets stay in the denominator.",
    "compare": "Extra distance compares each route with a straight line. Restriction penalty compares it with the full walking network or the same roads without one-way and turn restrictions. Both use only reachable destinations. Check the box to show the detour index with opacity proportional to the reachable share. Select the reachable share under “What to compare” for its separate map, where red marks 0%. A circle with no targets has no share.",
    "warning": "The map uses OSM data from 17 December 2026. Some paths and restrictions may be missing. Use it to compare models. It is unsuitable for navigation.",
    "archive": "PedestrianIntensityApp archive, September 2025. Lines retain the original PNG colours. Points were recovered from logs. The archive may include non-pedestrian routes, distances summed in a pixel and unit errors. Differences from the new profiles cannot be interpreted as changes in the city over time.",
    "hint": "Click the map to pin a point and compare profiles. Click a different place to select it, or click the pinned marker to release it.",
    "credit": "Base map · ",
    "loading": "Loading map…",
    "nearest": "Nearest node",
    "hover": "Hover over the map or tap it",
    "zoomIn": "Zoom in",
    "zoomOut": "Zoom out",
    "allText": "Sidewalks, local streets, unpaved paths and roadsides. Both sides of ordinary one-way streets are included.",
    "roadText": "Sidewalks, local streets and roadsides without dirt paths. Both sides of ordinary one-way streets are included.",
    "soilText": "Sidewalks, unpaved paths and two-way local streets. Other roadsides are excluded.",
    "pavedText": "This profile also counts two-way local access roads and residential streets unless marked unpaved or soft.",
    "carsText": "Driving follows road centre lines, one-way directions and turn restrictions.",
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
    "reachNote": "Percentage of reference network length reachable in the 1 km circle. Red means a smaller share.",
    "extraNote": "Mean extra metres travelled beyond the straight-line distance to each reachable destination.",
    "carsNote": "Only reachable destinations count. A short route can indicate an isolated section. Check the reachable share.",
    "zero": "The full walking network is its own reference, so its penalty is 0 m. Select “Extra distance” to compare with a straight line.",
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
    "detour": " · beyond straight line ",
    "none": "No reachable destinations",
    "guide": "Methods, metrics and graphs",
    "panel": "Map controls",
    "language": "Language",
    "reachToggle": "Show reachable network share",
    "carsElbow": "Mean ratio of driving distance to straight-line distance. Red means a longer detour.",
    "restricted": "Restricted industrial sites",
    "restrictedTitle": "Restricted access",
    "restrictedPin": "Pinned · restricted access",
    "restrictedName": "Industrial site",
    "explicitAccess": "OSM marks this site as restricted.",
    "fencedAccess": "OSM shows a fence and an access restriction at the perimeter.",
    "restrictedNote": "Internal paths are excluded from the reachable share.",
    "restrictedInfo": "Grey-purple shading marks industrial sites that the model treats as restricted. Restricted paths are excluded from routes and total network length within the circle. Public through routes remain available. The checkbox only changes the visibility of the shading.",
    "uslon": "Verkhny Uslon",
    "fadeNote": "Colour shows the detour index. The smaller the reachable share, the more transparent the layer.",
    "fadeHint": "Show the detour index by colour and the reachable share by opacity",
    "penalty": "Restriction penalty",
    "penaltyNote": "Mean extra metres compared with the full walking network for the same reachable destinations.",
    "carsPenalty": "Extra metres due to one-way roads and turn restrictions on the same network.",
    "losses": " · penalty "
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
 $('reachRow').title=ui.fadeHint;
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
const mobile=()=>innerWidth<=720,locations={archive:[55.792,49.13,innerWidth<=720?10:11],center:[55.791,49.12,15],north:[55.827,49.081,15],uslon:[55.7724121,48.988711,15]};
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
const profiles=['all','road','soil','paved','cars'],metrics=['length','elbow','reach','extra','penalty'];
const descriptions=()=>[ui.allText,ui.roadText,ui.soilText,ui.pavedText,ui.carsText];
let legacy=params.get('walk')==='archive'||!params.has('walk')&&params.has('mode');
if(params.get('walk')==='cars'&&!params.has('metric'))$('metric').value='elbow';
if(profiles.includes(params.get('walk')))$('walk').value=params.get('walk');
if(metrics.includes(params.get('metric')))$('metric').value=params.get('metric');
const profile=()=>$('walk').selectedIndex,metric=()=>$('metric').selectedIndex;
const family=p=>p===4?'w15c-':'w15h-';
const faded=()=>!legacy&&metric()===1&&$('reachToggle').checked;
$('reachToggle').checked=metric()===1&&params.get('fade')==='1';
let fixed=false,serial=0,timer,current;
const fmt=n=>n.toLocaleString(lang==='en'?'en-GB':'ru-RU',{maximumFractionDigits:3});
scale.addTo(map);
function save(){
 const p=map.getCenter();history.replaceState(null,'','?lang='+lang+'&walk='+(legacy?'archive':$('walk').value)+'&metric='+$('metric').value+(faded()?'&fade=1':'')+'&mode='+mode+'&view='+p.lat.toFixed(6)+','+p.lng.toFixed(6)+','+map.getZoom()+'&alpha='+$('alpha').value+'&base='+Number($('under').checked)+'&names='+Number($('labels').checked)+($('restrictedToggle').checked?'':'&restricted=0')+(fixed&&current?'&pin='+current.lat.toFixed(7)+','+current.lon.toFixed(7):''));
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
const packs=new Map(),indexes=new Map(),hoverCache=new Map(),hoverBlocks=new Map();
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
// Load the public access mask only for walking profiles. Hiding the fill
// never changes the mask used for values, including a pin from a shared URL.
const walking=()=>!legacy&&profile()!==4;
const restrictedPane=map.createPane('restricted',map.getPane('tilePane'));
restrictedPane.style.zIndex=210; // Above the base (1), below public routes (320).
restrictedPane.style.pointerEvents='none';
let restrictedTask,restrictedLayer;
$('restrictedToggle').checked=params.get('restricted')!=='0';
function showRestricted(){
 const show=walking()&&$('restrictedToggle').checked;
 $('restrictedRow').hidden=!walking();
 if(restrictedLayer){
  if(show)restrictedLayer.addTo(map);else restrictedLayer.remove();
 }
}
function loadRestricted(){
 if(!restrictedTask)restrictedTask=index('restricted14').then(data=>{
  restrictedLayer=L.geoJSON(data,{
   pane:'restricted',interactive:false,
   style:{color:'#9382ac',opacity:.95,weight:1.25,fillColor:'#9687ab',fillOpacity:.5}
  });
  showRestricted();
 });
 return restrictedTask;
}
function inRing([x,y],ring){
 let inside=false;
 for(let i=0,j=ring.length-1;i<ring.length;j=i++){
  const [ax,ay]=ring[i],[bx,by]=ring[j];
  if((ay>y)!==(by>y)&&x<ax+(bx-ax)*(y-ay)/(by-ay))inside=!inside;
 }
 return inside;
}
function restrictedAt(ll){
 const point=[ll.lng,ll.lat];
 for(const layer of restrictedLayer.getLayers()){
  if(!layer.getBounds().contains(ll))continue;
  const {geometry}=layer.feature;
  const polygons=geometry.type==='Polygon'?[geometry.coordinates]:geometry.coordinates;
  for(const [outer,...holes] of polygons){
   if(inRing(point,outer)&&!holes.some(h=>inRing(point,h)))return layer;
  }
 }
 return null;
}
$('restrictedToggle').onchange=()=>{showRestricted();save()};
function tile(n=256){let c=document.createElement('canvas');c.width=c.height=n;return c}
const opts={minZoom:9,maxZoom:19,noWrap:true,updateWhenIdle:true,keepBuffer:1};
const TRANSPARENT='data:image/gif;base64,R0lGODlhAQABAAD/ACwAAAAAAQABAAACADs=';
// The reachability raster is shared by two separately generated PNG headers.
// Its colour palette shows reach alone. Its alpha palette masks the index,
// independent of the colour scale and the user's layer opacity slider.
async function pngImage(parts){
 const img=new Image(),url=URL.createObjectURL(new Blob(parts,{type:'image/png'}));
 try{img.src=url;await img.decode();return img}
 finally{URL.revokeObjectURL(url)}
}
// Both distance layers have their own precomputed indices. Only the occupied
// positions are shared with mean length. The IDAT contains 512 unfiltered rows.
function paintDistance(el,header,indices,mask){
 const ctx=el.getContext('2d'),img=ctx.createImageData(512,512),pixels=img.data;
 if(mask.length!==513*512)throw Error('Invalid length tile');
 let pos=0,j=0,k=0;
 for(let y=0;y<512;y++){
  if(mask[pos++]!==0)throw Error('Unexpected PNG filter');
  for(let x=0;x<512;x++,k+=4){
   if(!mask[pos++])continue;
   const value=indices[j++];
   if(!value)throw Error('Missing distance index');
   const c=41+value*3; // PLTE starts after PNG signature, IHDR and chunk header.
   pixels[k]=header[c];pixels[k+1]=header[c+1];pixels[k+2]=header[c+2];pixels[k+3]=255;
  }
 }
 if(j!==indices.length)throw Error('Distance/length coverage mismatch');
 ctx.putImageData(img,0,0);
}
function pngLayer(kind){
 const m=metric(),p=profile(),old=legacy,fade=faded();
 const sparse=!old&&m>=3,canvas=fade||sparse,group=p+(kind.startsWith('dots')?'p':'l');
 const name=old?'xyz-'+kind:(sparse?'w15':'w14')+group+m+'-';
 const maskName='w14'+group+(sparse?'0-':'2-'),headerId=Math.min(m,3)*2+Number(kind.endsWith('log'));
 const header=file=>memo(packs,file,10,()=>read(file));
 async function colour(){
  const palette=await header('w14palette.bin'),len=palette.byteLength/8;
  return new Uint8Array(palette,len*headerId,len);
 }
 const layer=new (L.GridLayer.extend({createTile(c,done){
   const el=canvas?tile(512):document.createElement('img');
   el.className='atlas';
   if(!canvas){
    el.alt='';el.decoding='async';
    el.onload=()=>{URL.revokeObjectURL(el.src);done(null,el)};
    el.onerror=()=>{URL.revokeObjectURL(el.src);const e=Error('PNG '+name);report(e);done(e,el)};
   }
   function blank(){if(canvas)done(null,el);else el.src=TRANSPARENT}
   (async()=>{
    const key=c.z+'/'+c.x+'/'+c.y;
    const entry=(await index(name))[key];
    if(!entry||overlay!==this){blank();return}
    if(sparse){
     const cover=(await index(maskName))[key];
     if(overlay!==this){blank();return}
     if(!cover)throw Error('Missing length mask '+maskName+key);
     const [palette,indices,mask]=await Promise.all([
      colour(),block(name,entry,packs,10).then(b=>unpack(b,'deflate')),
      block(maskName,cover,packs,10).then(b=>unpack(b.subarray(8,b.length-16),'deflate'))
     ]);
     if(overlay===this)paintDistance(el,palette,indices,mask);
     done(null,el);
    }else if(fade){
     const mask=(await index(maskName))[key];
     if(overlay!==this){blank();return}
     if(!mask)throw Error('Missing reachability tile '+maskName+key);
     const [rgb,alpha]=await Promise.all([
      Promise.all([colour(),block(name,entry,packs,10)]).then(pngImage),
      Promise.all([header('w14opacity.bin'),block(maskName,mask,packs,10)]).then(pngImage)
     ]);
     if(overlay===this){
      const ctx=el.getContext('2d');
      ctx.imageSmoothingEnabled=false;
      ctx.drawImage(rgb,0,0);
      ctx.globalCompositeOperation='destination-in';
      ctx.drawImage(alpha,0,0);
     }
     done(null,el);
    }else{
     const bytes=await block(name,entry,packs,10);
     if(overlay!==this){blank();return}
     const parts=old?[bytes]:[await colour(),bytes];
     el.src=URL.createObjectURL(new Blob(parts,{type:'image/png'}));
    }
   })().catch(e=>{report(e);done(e,el)});
   return el;
 }}))({...opts,tileSize:512,maxNativeZoom:16,zIndex:320,bounds:[[S,W],[N,E]]});
 return layer;
}
function opacity(){const a=$('alpha').value;$('pct').textContent=a+'%';overlay?.setOpacity(a/100);restrictedPane.style.opacity=a/100;save()}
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
 $('fadeKey').hidden=!faded();
 $('bar').classList.toggle('zero',!legacy&&profile()===0&&metric()===4);
 $('fresh').setAttribute('aria-pressed',String(!legacy));$('old').setAttribute('aria-pressed',String(legacy));
 $('choices').hidden=$('method').hidden=legacy;$('archiveInfo').hidden=!legacy;
 $('stamp').textContent=legacy?ui.oldStamp:ui.stamp;
 $('what').textContent=legacy?ui.length:$('metric').selectedOptions[0].textContent;
 $('unit').textContent=legacy?ui.km:[ui.km,'×','%',ui.m,ui.m][metric()];
 if(!legacy){
  const p=profile(),m=metric();
  $('who').textContent=descriptions()[p];
  $('source').textContent=ui.extent+fmt([12946,9126,11332,7552,8269][p])+ui.circle;
  const lo=[.3,1,0,0,0][m],hi=[3,5,100,1000,1000][m],offset=[0,0,1,10,10][m];
  const ticks=Array.from({length:5},(_,i)=>{
   const a=i/4,v=log?(lo+offset)*((hi+offset)/(lo+offset))**a-offset:lo+(hi-lo)*a;
   return (m>=3&&i===4?'≥':'')+fmt(Number((m===2?100-v:v).toFixed(m>=3?0:m===2?1:2)));
  });
  $('ticks').innerHTML=ticks.map(n=>'<span>'+n+'</span>').join('');
  $('note').textContent=[ui.lengthNote,ui.elbowNote,ui.reachNote,ui.extraNote,ui.penaltyNote][m];
  if(p===4)$('note').textContent=[ui.carsNote,ui.carsElbow,ui.reachNote,ui.extraNote,ui.carsPenalty][m];
  if(p===0&&m===4){
   $('unit').textContent='0'+ui.mSuffix;
   $('ticks').replaceChildren();
   $('note').textContent=ui.zero;
  }
  if(faded())$('note').textContent=ui.fadeNote;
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
let oldRoads=[],oldHouses=[],boxRoads=[],boxHouses=[],boxGroups,activeArchive=legacy;
const extensions=new Map();
let contextFiles,contextRequest;
function contextInView(){
 if(legacy)return false;
 if(!contextFiles){
  contextRequest??=index('context14').then(files=>{contextFiles=files;details()}).catch(report);
  return false;
 }
 // A cell intersecting the extension is included even when only partly visible.
 const b=map.getBounds().pad(.03);
 const i=Math.max(0,Math.floor((b.getWest()-W)*50)),j=Math.floor((b.getEast()-W)*50);
 if(i>j)return false;
 for(let r=Math.max(0,Math.floor((b.getSouth()-S)*100));r<contextFiles.cells.length&&r<=(b.getNorth()-S)*100;r++)
  if(contextFiles.cells[r].slice(i,j+1).includes('1'))return true;
 return false;
}
// The supplemental geometry is clipped to the archive rectangle minus the old city.
// Each set is an independent gzip stream split into short, ordered chunks.
async function extension(key){
 const chunks=await Promise.all(Array.from({length:contextFiles[key]},(_,i)=>read('context14-'+key+'-'+i+'.bin')));
 return unpack(await new Blob(chunks).arrayBuffer());
}
function addContext(key,apply){
 if(extensions.has(key)||!contextInView())return;
 extensions.set(key,extension(key).then(bytes=>{
  apply(bytes);
  if(!legacy){
   if(key==='names'||key==='numbers')showContext(false);
   else if(base&&map.hasLayer(base))base.redraw();
  }
 }).catch(report));
}
function showContext(redraw=true){
 activeArchive=legacy;
 roads=legacy?oldRoads:boxRoads;
 addresses=legacy?oldHouses:boxHouses;
 if(redraw&&base&&map.hasLayer(base))base.redraw();
 if(canvasLabels&&$('labels').checked)paintLabels();
}
async function loadBase(){
 groups=baseFeatures(await asset('base-51ebb071-92e9-3ead-abe0-7ef3da04fcaf'));
 boxGroups=groups.slice();
 base=new (L.GridLayer.extend({createTile(c){const t=tile();paintBase(t,c,legacy?groups:boxGroups);return t}}))({...opts,zIndex:1});
 if($('under').checked)base.addTo(map);
 details();
}
async function loadLabels(){
 const extra=JSON.parse(decoder.decode(await asset('metrics-b7b9c6f6-a646-3152-8fe3-341b949c753c')));
 roads=oldRoads=boxRoads=extra.streets.map(decorate).sort((a,b)=>a.rank-b.rank);
 const pane=map.createPane('letters');pane.style.zIndex=430;pane.style.pointerEvents='none';
 canvasLabels=L.DomUtil.create('canvas','leaflet-zoom-hide',pane);canvasLabels.hidden=!$('labels').checked;
 details();
}
function addFeatures(key){
 addContext(key,bytes=>{
  baseFeatures(bytes).forEach((features,i)=>{
   if(features.length)boxGroups[i]=groups[i].concat(features);
  });
 });
}
function details(){
 if(legacy!==activeArchive)showContext();
 const zoom=map.getZoom();
 if(base&&$('under').checked){
  addFeatures('map');
  if(zoom>=13)addFeatures('buildings');
  if(zoom>=15){
   pathTask??=asset('paths-027ee3f8-d61c-35fa-8304-d042265fbec5').then(bytes=>{
    groups[5]=baseFeatures(bytes)[5];boxGroups[5]=groups[5].concat(boxGroups[5]);
    if(map.hasLayer(base))base.redraw();
   }).catch(report);
   addFeatures('fine');
  }
 }
 if(canvasLabels&&$('labels').checked){
  addContext('names',bytes=>{
   boxRoads=oldRoads.concat(JSON.parse(decoder.decode(bytes)).map(decorate)).sort((a,b)=>a.rank-b.rank);
  });
  paintLabels();
  if(zoom>=16){
   addressTask??=asset('addresses-721930c3-4c46-330a-80d4-c772ffc7f055').then(bytes=>{
    oldHouses=JSON.parse(decoder.decode(bytes));boxHouses=oldHouses.concat(boxHouses);
    addresses=legacy?oldHouses:boxHouses;
    if($('labels').checked)paintLabels();
   }).catch(report);
   addContext('numbers',bytes=>{boxHouses=oldHouses.concat(JSON.parse(decoder.decode(bytes)))});
  }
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
 if(reset){fixed=false;current=null;details()}
 else if(!current)fixed=false; // a cancelled pending pin must not lock out hover
 
 showRestricted();
 if(walking())loadRestricted().catch(report);
 select(mode);probe(current);
 if(!legacy&&current&&current.family!==family(profile())){
   const prev=current,ticket=serial;
   // Allow for the 1.5 m offset of one-way verges when switching to or from driving.
   const radius=12;
   nearest(L.latLng(prev.lat,prev.lon),ticket,radius).then(hit=>{
    if(ticket!==serial||!hit)return;
    probe(hit);save();
   }).catch(report)
 }
}
$('old').onclick=()=>{legacy=true;refresh(true)};
$('fresh').onclick=()=>{legacy=false;refresh(true)};
$('walk').onchange=()=>refresh();
$('metric').onchange=()=>{$('reachToggle').checked=false;refresh()};
$('reachToggle').onchange=()=>{
 $('metric').value='elbow';
 refresh();
};

const marker=L.circleMarker([0,0],{radius:6,fillColor:'#fff',fillOpacity:.85,color:'#112930',weight:2,interactive:false});
async function nearest(ll,request,match=0){
 const z=map.getZoom(),{x,y}=map.project(ll,19);
 // Hover records sample paths at discrete points. At z19, 18 pixels cover
 // only about 3 metres in Kazan, so the middle of a sampled edge could not
 // be selected. Allow up to 12 metres of snapping (20 m sample spacing);
 // an explicit profile-rematch radius remains strict.
 const metresPerPixel=map.distance(ll,map.unproject([x+1,y],19));
 const r=match||Math.max(18*2**(19-z),12/metresPerPixel);
 const old=legacy,selected=profile();
 if(!old&&(ll.lat<S||ll.lat>N||ll.lng<W||ll.lng>E))return;
 let zone;
 if(!old&&selected!==4){
  await loadRestricted();
  if(request!==serial)return;
  zone=restrictedAt(ll);
 }
 const name=old?'hover-':family(selected),idx=await index(name);
 const fields=selected===4?[4]:[0,1,2,3],stride=8+fields.length*10;
 // A public street or overpass may cross a site. Only allow samples within
 // about 2 m (12 pixels at z19) inside the same polygon. Never snap across its fence.
 let best=zone?Math.min(r*r,144):r*r,p;const work=[];
 for(let i=Math.floor((x-r)/4096);i<=Math.floor((x+r)/4096);i++)for(let j=Math.floor((y-r)/4096);j<=Math.floor((y+r)/4096);j++){
  const entry=idx[i+'/'+j];if(!entry)continue;
  const dx=Math.max(0,Math.abs(x-(i+.5)*4096)-2048),dy=Math.max(0,Math.abs(y-(j+.5)*4096)-2048);
  if(dx*dx+dy*dy<best)work.push([dx*dx+dy*dy,entry,i,j])
 }
 work.sort((a,b)=>a[0]-b[0]);
 for(const [min,entry,i,j] of work){
  if(request!==serial||min>=best)break;
  const bytes=old?await block(name,entry,hoverCache,6):
   await memo(hoverBlocks,name+i+'/'+j,64,async()=>unpack(await block(name,entry,hoverCache,6),'deflate'));
  if(request!==serial)return;
  if(!old&&bytes.byteLength%stride)throw Error('Invalid profile data '+name);
  const v=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
  if(!old){
   for(let k=0;k<v.byteLength;k+=stride){
    const px=i*4096+v.getUint16(k),py=j*4096+v.getUint16(k+2),d=(px-x)**2+(py-y)**2;
    if(d>=best||v.getUint16(k+8+10*fields.indexOf(selected))===65535)continue;
    if(zone&&restrictedAt(map.unproject([px,py],19))!==zone)continue;
    best=d;
    const vals=profiles.map((_,q)=>{
     if(family(q)!==name)return null;
     const h=k+8+fields.indexOf(q)*10,c=v.getUint16(h);
     return c===65535?null:[v.getUint16(h+2)/1000,ratio(v.getUint16(h+4)),c===65534?null:c/100,v.getUint16(h+6),v.getUint16(h+8)];
    });
    p={px,py,vals,family:name,total:v.getUint32(k+4)};
   }
   continue;
  }
  for(let k=0;k<v.byteLength;k+=16){
   const px=v.getInt32(k),py=v.getInt32(k+4),d=(px-x)**2+(py-y)**2;
   if(d<best){best=d;p={px,py,count:v.getInt32(k+8),value:v.getInt32(k+12)/1000}}
  }
 }
 if(zone&&!p)return {lat:ll.lat,lon:ll.lng,zone:zone.feature.properties||{},family:family(selected)};
 if(p){
  // A boundary node can quantise a fraction of a pixel outside the frame.
  const at=map.unproject([p.px,p.py],19);
  p.lat=old?at.lat:Math.max(S,Math.min(N,at.lat));
  p.lon=old?at.lng:Math.max(W,Math.min(E,at.lng));
 }
 return p;
}
function ratio(code){return code<60000?code/1000:60+(code-60000)/10}
function probe(p){
 current=p;
 $('title').textContent=fixed?ui.pinned:ui.nearest;
 $('value').textContent=p&&p.count?fmt(p.value)+ui.kmSuffix:'—';
 $('counts').textContent=legacy&&p?ui.nodes+fmt(p.count):ui.empty;
 if(!legacy){
  const vals=p?.vals?.[profile()],m=metric();
  $('value').textContent='—';
  $('counts').textContent=p?ui.outside:ui.hover;
  if(vals){
   const [km,k,c,extra,penalty]=vals;
   const delta=n=>(n===65535?'≥':'+')+fmt(n)+ui.mSuffix;
   const labels=[fmt(km)+ui.kmSuffix,fmt(k)+' ×',c==null?'—':fmt(c)+' %',delta(extra),delta(penalty)];
   $('value').textContent=k||m===2?labels[m]:'—';
   $('counts').textContent=k?ui.path+labels[0]+ui.index+fmt(k)+ui.available+labels[2]+(m===4?ui.losses+labels[4]:ui.detour+labels[3]):ui.none;
  }
 }
 const restricted=walking()&&!!p?.zone;
 $('probe').classList.toggle('restricted',restricted);
 if(restricted){
  $('title').textContent=fixed?ui.restrictedPin:ui.restrictedTitle;
  $('value').textContent=p.zone['name:'+lang]||p.zone.name||ui.restrictedName;
  const reason=p.zone.evidence==='access'?ui.explicitAccess:p.zone.evidence==='perimeter'?ui.fencedAccess:'';
  $('counts').textContent=[reason,ui.restrictedNote].filter(Boolean).join(' ');
 }
 $('coords').textContent=p?p.lat.toFixed(6)+', '+p.lon.toFixed(6):'';
 if(p)marker.setLatLng([p.lat,p.lon]).addTo(map);else marker.remove();
}
function lookup(ll,pin){
 const request=++serial;clearTimeout(timer);
 // Invalidate the previous selection immediately; a second click or a
 // profile change may arrive before the asynchronous block lookup finishes.
 if(pin){fixed=true;probe(null);save()}
 timer=setTimeout(async()=>{
  try{const p=await nearest(ll,request);if(request===serial){fixed=pin&&!!p;probe(p);if(pin)save()}}
  catch(e){if(request===serial){fixed=false;probe(null);if(pin)save();report(e)}}
 },pin?0:55);
}
map.on('mousemove',e=>{if(!fixed)lookup(e.latlng,false)});
map.on('click',e=>{
 // Click a different place to select it directly. Clicking the current
 // marker again releases it; do not consume every second map click.
 const at=current&&map.latLngToContainerPoint([current.lat,current.lon]);
 if(fixed&&at&&map.latLngToContainerPoint(e.latlng).distanceTo(at)<=8){
  fixed=false;serial++;clearTimeout(timer);probe(null);save();
 }else lookup(e.latlng,true);
});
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

