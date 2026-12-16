// Each chapter has a localised title and text. Equations are shared by all languages.
const chapters=[
[
 ['Картаны ничек укырга','Как читать карту','Reading the map'],
 ['Кызыл төс әйләнеч юлның озынлыгын күрсәтә. Шәмәхә төс коляска белән барып җитеп булмаган урыннарның өлешен күрсәтә. Берсен генә калдырып карагыз. Икесен дә сайлаганда төсләр кушыла. Соры төс чагыштыру өчен нигез булмаганда гына кулланыла. Башта ул сүндерелгән.',
 'Красный отвечает на вопрос «Насколько длиннее путь, когда он есть?». Фиолетовый — «Как часто путь для коляски вообще не найден?». Включите одну галочку для чистой шкалы. Вместе цвета смешиваются. Серый по умолчанию выключен.',
 'Red answers “How long is the detour when a route exists?” Purple asks “How often is there no wheelchair route in the model?” Select one for an unmixed scale. Grey is off by default.'],
 ['Буяу булмаса, юлның уңайлы булуы турында нәтиҗә ясап булмый. Күрсәткеч сүнгән, якында керү урыны юк яки санны исәпләп булмый. Төгәл саннар өчен объектлар һәм транспорт катламнарын сүндереп, керү урынына басыгыз.',
 'Прозрачный участок не доказывает доступность. Рядом может не быть входов, показатель выключен, не определён или доля разрывов равна нулю. Чтобы увидеть исходные числа, выключите объекты и транспортные маркеры и нажмите на вход. Фильтры маркеров не меняют исходные пары.',
 'Clear areas may have no nearby entrances, an inactive or undefined measure, or zero gaps. Transparency does not prove access. Hide object and transit markers and select an entrance for the original counts. Marker filters do not change the pairs.']
],[
 ['Юллар һәм дүрт профиль','Граф и четыре профиля','Network and four profiles'],
 ['OSM нокталары — граф түбәләре, алар арасындагы юллар — кырлар. Юнәлеш һәм җәяү йөрү рөхсәте исәпкә алына. Дейкстра алгоритмы рөхсәт ителгән юллар арасыннан иң кыскасын таба.',
 'В графе узлы OSM соединены участками пути. Учитываем направление и разрешение пешего прохода. Алгоритм Дейкстры ищет минимальную сумму длин разрешённых участков в метрах. При отсутствии пути расстояние считается бесконечным.',
 'OSM nodes are joined by directed segments. Foot access and direction matter. Dijkstra finds the shortest sum of permitted lengths in metres. Missing routes have infinite distance.'],
 'd(A,B) = min Σ ℓ(e)\nSTRICT = CONFIRMED\nPOTENTIAL = STRICT + UNKNOWN\nASSISTED = POTENTIAL + LIMITED',
 ['STRICT — расланган юллар гына. POTENTIAL билгесезләрне дә, ASSISTED ярдәм кирәк булганнарны да кертә. WALK — җәяү йөрү. Коляска өчен киңлек, авышлык, бордюр, баскыч һәм юл өслеге исәпкә алына.',
 'STRICT оставляет подтверждённые участки. POTENTIAL добавляет неизвестные, ASSISTED ещё и ограниченно доступные. BLOCKED исключён для коляски. WALK допускает обычный пеший проход, включая лестницы. Проверяем ширину, уклон, бордюры, покрытие, ступени и запреты. Известное препятствие имеет приоритет над wheelchair=yes. Пороги модели ниже.',
 'STRICT uses confirmed links. POTENTIAL adds unknown conditions. ASSISTED also includes limited access. All three exclude blocked links. WALK uses foot access, including stairs. Width, slope, kerbs, surface, steps and restrictions matter. Known barriers override wheelchair=yes. Model thresholds follow.'],
 'width ≥ 0.90 m   |incline| ≤ 8%   kerb ≤ 0.03 m'
],[
 ['Һәр керү урыны тирәсендә 2 км','Скользящее окно в 2 км','Overlapping 2 km windows'],
 ['Һәр A ноктасы өчен турыдан 2 км эчендәге башка B нокталарын сайлыйбыз. D — Җир өслеге буйлап ара. A → B һәм B → A аерым санала. Юл түгәрәктән читкә чыгып кире кайта ала.',
 'Каждый вход A служит центром собственного круга. Выбираем другие входы B на расстоянии D до 2 км по поверхности Земли. Широта φ и долгота λ в радианах. Направления A → B и B → A считаем отдельно. Путь может выйти за круг, пересечь границы тайлов и вернуться.',
 'Each entrance A gets its own circle. B is another entrance within 2 km of A along the Earth’s surface. Latitude φ and longitude λ are in radians. A → B and B → A count separately. Routes may leave the circle, cross tiles and return.'],
 'h = sin²(Δφ/2) + cos φ₁ cos φ₂ sin²(Δλ/2)\nD = 2 × 6 371 008.8 × asin(√h) ≤ 2 000 m',
 ['Казанда 15 102 керү урыны һәм 26 924 456 юнәлешле пар. Ике керү урынының күршесе юк.',
 'В Казани 15 102 входа и 26 924 456 направленных пар. У двух входов нет соседей. Они не дают заливки ни в одном режиме.',
 'Kazan has 15,102 entrances and 26,924,456 ordered pairs. Two entrances have no neighbours and contribute no colour.']
],[
 ['Кызыл төс · терсәк индексы','Красный · индекс локтя','Red · detour ratio'],
 ['C — коляска белән юл озынлыгы, W — җәяүле юлы, D — туры ара. Һәр парның нисбәтен аерым табып, аннары уртачасын исәплибез. Транспорт кулланылмый.',
 'C — кратчайший путь для коляски, W — обычный пеший путь, D — расстояние по прямой. Без транспорта. Сначала делим длины внутри каждой пары, затем усредняем полученные отношения. N означает число пригодных пар для выбранной базы.',
 'C is the wheelchair distance, W the walking distance and D the direct distance. No transit. Divide within each pair first, then average the ratios. N counts valid pairs for each baseline.'],
 'I = Σ(C / D) / N   |   I = Σ(C / W) / N\nC < ∞    0.000001 m < (D | W) < ∞',
 ['Юл табылмаса яки бүлүче нульгә якын булса, парны уртачага кертмибез. 600 м урынына 900 м — 1,5 тапкыр, ягъни 50% озынрак.',
 'Исключаем бесконечные расстояния и знаменатели ≤ 0,000001 м. При N = 0 индекса нет. Если пешком 600 м, а на коляске 900 м, отношение равно 1,5. Это на 50 % длиннее. Цвет перестаёт темнеть на 3, сами значения не обрезаются.',
 'Omit infinite distances and denominators ≤ 0.000001 m. With N = 0 the ratio is undefined. For a 600 m walk and 900 m wheelchair route, 1.5 means 50% longer. Colour saturates at 3, values remain uncapped.']
],[
 ['Шәмәхә һәм соры төсләр','Фиолетовый и серый · разрывы','Purple and grey · route gaps'],
 ['B — чагыштыру өчен алынган парлар саны, G — шулар арасында коляска юлы табылмаган парлар. Туры ара белән чагыштырганда барлык күршеләрне, җәяүле юлы белән чагыштырганда җәяү барып җитеп булган күршеләрне генә алабыз.',
 'B — число направлений для проверки, G — сколько из них без пути для коляски. В режиме «Коляска / прямая» берём всех соседей, даже если пешего пути тоже нет. В режиме «Коляска / пешком» берём только соседей, до которых можно дойти пешком. Так можно отделить специфические для коляски разрывы.',
 'B counts eligible destinations, G counts those with no wheelchair path. The direct baseline includes all neighbours, even if walking also fails. The walking baseline includes only destinations reachable on foot. This isolates wheelchair-specific gaps.'],
 'F = G / B    (B > 0)\n0 / 10 = 0%    7 / 10 = 70%    10 / 10 = 100%',
 ['B нуль булса, өлеш билгесез. Күршеләр бар, ләкин индекс та, ачыкланган өзеклек тә юк икән, соры төсне кабызып карагыз. OSM тулы булмаска мөмкин.',
 'При B = 0 доля не определена. Серый показывает входы, у которых есть соседи, но нет ни вычислимого индекса, ни выявленных разрывов. Например, пеший граф изолирован. Пропуск в OSM и реальный барьер могут выглядеть одинаково.',
 'If B = 0 the share is undefined. Grey marks entrances with neighbours but neither a defined ratio nor an identified gap, for example an isolated walking network. Incomplete OSM data can look like a real barrier.']
],[
 ['Мисал · Волгоград урамы, 3','Пример · Волгоградская, 3','Example · 3 Volgogradskaya'],
 ['POTENTIAL. 3 836 күршенең 3 198енә җәяү, 921енә коляска белән барып була. Коляска юлы булган парлар өчен уртача аерма 3,8% кына.',
 'В POTENTIAL из 3 836 соседей пешком достижимы 3 198, на коляске 921. По этим 921 направлениям средний индекс к ходьбе равен 1,038. Обход всего 3,8 %, хотя к большинству соседей путь не найден.',
 'In POTENTIAL, 3,198 of 3,836 neighbours are reachable on foot and 921 by wheelchair. The latter average just 3.8% extra distance versus walking, yet most destinations have no wheelchair route.'],
 'W → (3 198 − 921) / 3 198 ≈ 71.2%\nD → (3 836 − 921) / 3 836 ≈ 76.0%'
],[
 ['Төс һәм карта масштабы','Как из точек получается заливка','From points to colour'],
 ['Буяу радиусы R якынча 500 яки 55 м. Зур масштабта нокталар күренә. Тайл читендәге керү урыннары да исәпкә алына. Радиусны үзгәртү маршрутларны үзгәртми.',
 'Радиус пятна R около 500 или 55 м. В пикселях это R × 2ᶻ / 88 000, где z — масштаб. Вклад входа на расстоянии r убывает к краю пятна. Входы за краем тайла тоже участвуют. Окно маршрутов остаётся 2 км.',
 'The visual radius R is about 500 or 55 m. Pixel radius is R × 2ᶻ / 88,000 at zoom z. Influence falls with distance r and includes entrances across tile edges. Routing still uses 2 km.'],
 ['z14 масштабында һәр пиксель аерым исәпләнә. z9–13 өчен дүрт пиксельдән бер пиксель ясала. z15–19 масштабында браузер һәр пиксельне керү урыннары буенча исәпли.',
 'На GitHub Pages каждый пиксель z14 рассчитан по входам. Для z9–13 цвет складывается из четырёх пикселей следующего уровня с учётом прозрачности. На z15–19 браузер рассчитывает каждый пиксель заново по входам. Цвет обзорного пикселя может отличаться от значения в одной точке под курсором.',
 'On GitHub Pages each z14 pixel is computed from entrances. At z9–13 each pixel combines four finer pixels weighted by opacity. At z15–19 the browser evaluates each pixel directly from the entrances. Overview colour may differ from a point reading.'],
 'q = (r / R)²\nw = (1 − q)² / (0.025 + q)   [q < 1]\nX = Σ(w × x) / Σw    k = min(1, Σw / 3)',
 ['Курсор астындагы күрсәткеч һәм керү урыны өчен исәпләнгән саннар аерым күрсәтелә. Һәр төс аерым исәпләнә. Радиустан читтә авырлык нуль. X — индексның яки өзеклек өлешенең үлчәүле уртачасы. k читтә төсне йомшарта. α — үтә күренмәүчәнлек.',
 'Подсказка при наведении вычисляет X в точке курсора до сглаживания пикселей. Над маркером отдельно показан расчёт самого входа. Вне круга вес нулевой. X — взвешенное среднее индексов или долей входов, отдельно по каждому показателю. Нулевые доли учитываются. Для серого берём только вес серых входов. Коэффициент k смягчает края. α — непрозрачность.',
 'Hover shows X at the pointer before pixel smoothing. Over a dot, the entrance values appear separately. Outside the circle weight is zero. X averages entrance ratios or fractions independently, including zero fractions. Grey uses only grey weights. k softens the edges. α is opacity.'],
 't = min(1, max(0, (X(I) − 1) / 2))\nHSL = (16°, 30% + 70% × t, 64% − 20% × t)\nα₁ = k × (0.17 + 0.43t)\nα₂ = k × 0.60 × X(F)    α₃ = k × 0.25',
 ['Астан өскә соры, кызыл, шәмәхә төсләр салына. Төс куелыгы бөтен катламга тәэсир итә. 16 нчы масштабтан башлап шәмәхә кайма өзеклек булуын күрсәтә.',
 'Снизу вверх накладываем серый (3), красный (1), фиолетовый (2). Верхний цвет закрывает долю α нижнего. Ползунок меняет непрозрачность всей заливки. С масштаба 16 видны точки. Фиолетовый ободок красной точки означает, что есть и разрывы.',
 'Composite grey (3), red (1), then purple (2). Each covers fraction α of what is below. Intensity scales the full overlay. Entrance dots start at zoom 16. A purple rim on red means gaps coexist with finite routes.']
],
[
 ['Юлларның үзара бәйләнеше','Связность и размер острова','Connectivity and island size'],
 ['Бер төркемдә һәр ноктадан икенчесенә барып кире кайтып була. L — төркем эчендәге юлларның гомуми озынлыгы, метрларда. Транспорт һәм ясалма тоташтыргычлар саналмый.',
 'Остров — компонента сильной связности. Из любой её точки можно попасть в любую другую и вернуться. L — сумма длин физических участков внутри острова, в метрах. Транспорт и виртуальные соединители длину не увеличивают. Шкала логарифмическая.',
 'An island is a strongly connected component. Every point can reach every other and return. L sums internal physical segments in metres, excluding vehicle and virtual links. The scale is logarithmic.'],
 's = ln(L / 20) / ln(5 000 000 / 20)\n0 → 20 m    0.5 → 10 km    1 → 5 000 km',
 ['20 метрга кадәр кызыл, 10 км — сары, 5 000 км һәм озынрак — яшел. Бу төсләр юлның сыйфатын күрсәтми.',
 'До 20 м включительно цвет красный, при 10 км жёлтый, от 5 000 км зелёный. Между ними цвета плавно переходят друг в друга. Здесь красный означает малую сеть. Он не измеряет обход.',
 'Red up to 20 m, yellow at 10 km, green from 5,000 km, with interpolation in between. Red here means a small network, not a detour.']
],[
 ['Тоташкан объектлар · OSM','Подключённые объекты и теги OSM','Connected objects and OSM tags'],
 ['Туры тоташу — керү урыны һәм юл бер үк ноктада. 12 м га кадәр якындагы юлга тоташу фараз гына. Яшел төс өчен керү урыны да, STRICT челтәренә тоташу да расланырга тиеш. Саргылт — билгесез, шәмәхә — ярдәм белән, кызыл — киртә, соры — тоташу юк.',
 'Прямое подключение означает общий узел с дорогой. Подход по близости до 12 м остаётся гипотезой. Зелёный требует подтверждённого входа и связи с физическим участком в STRICT. Янтарный означает возможную связь, фиолетовый — только с помощью, красный — запрет или барьер, серый — связи нет. Числа у галочек относятся ко всему городу.',
 'Direct means the entrance shares a node with a path. A nearby connection up to 12 m is inferred. Green requires a confirmed entrance and a physical network link in STRICT. Amber is potential, purple requires help, red is blocked and grey is unconnected. Counts are citywide.'],
 'entrance=main + wheelchair=yes\nhighway=footway + wheelchair=yes\nhighway=steps + wheelchair=no',
 ['Ике яшел ноктада да керү урыны һәм җәяүле юлы билгеләнгән. Баскыч аерым, ул исәпкә керми. Яшел төс бөтен юлның уңайлы булуын расламый.',
 'В двух зелёных точках присутствуют первые две комбинации. Третья описывает отдельную лестницу, исключённую для коляски. Подтверждён ближайший подход по снимку OSM от 13.12.2026. Это не проверка всего маршрута на местности.',
 'Both green entrances have the first two tag combinations. The third marks a separate staircase excluded for wheelchairs. This describes the immediate approach in OSM on 13 Dec 2026, not a field survey of the entire journey.'],
 'OSM'
],[
 ['Транспорт аша тоташу','Объединение транспортом','Transit merges'],
 ['Маршруттагы тукталышлар эзлекле тоташа. Керү һәм чыгу мөмкинлеге исәпкә алына. Зәңгәр — иң зур җәяүле төркем, кура җиләге төсендә — транспорт аша кушылганнары. Квадратлар — тукталышлар.',
 'Добавляем направленные связи между последовательными остановками маршрута OSM с учётом посадки, высадки и статуса доступности. Если несколько пеших островов входят в одну новую компоненту, синим отмечаем крупнейший по числу входов, малиновым остальные, квадратами остановки. При включённых объектах смотрите на ободок.',
 'Add directed edges between consecutive OSM stops, respecting boarding, alighting and accessibility. If walking components merge, blue marks the largest by entrance count, pink the others and squares the stops. With object markers enabled, read the rim.'],
 'ΔN = N(walk + transit) − N(walk)\n7 035 − 6 846 = 189',
 ['Өстәмә керү урыннары саны күрсәтелә. Расписание һәм конкрет рейс тикшерелми.',
 'Прирост считаем для группы выбранного входа. Это число дополнительных взаимно достижимых входов. Расписание и доступность конкретного рейса не моделируются.',
 'The difference counts newly mutually reachable entrances for the selected group. No timetable or real-time vehicle access is modelled.']
],[
 ['Төзәтү чиратын билгеләү','Приоритет ремонта и графы','Repair priorities and graphs'],
 ['POTENTIAL, транспортсыз. Җәяү үтеп булган, ләкин коляска өчен ябык бер участокны ачабыз. A һәм B арасында элекке юл белән яңа участок аша ике юнәлешне чагыштырабыз.',
 'Фиксируем POTENTIAL без транспорта и те же пары в 2 км. Открываем один двусторонний участок u–v длины L, разрешённый пешком и закрытый для коляски. Сравниваем прежний путь C с двумя направлениями через участок. Пеший путь W остаётся прежним.',
 'Use POTENTIAL without transit and the same 2 km pairs. Open one two-way section u–v of length L allowed on foot but excluded for wheelchairs. Compare the old route C with both alternatives. Walking distance W remains fixed.'],
 'C′ = min(C, d(A,u) + L + d(v,B), d(A,v) + L + d(u,B))\nK = a + b × L\nS = Σ[(C − C′) / W] / K',
 ['K — шартлы чыгым. Мәсәлән, 10 м юл өслеген төзәтү 2 + 0,12 × 10 = 3,2 берәмлек тора. S зуррак булса, бер үк чыгымга файда күбрәк.',
 'K — условные затраты, a — фиксированная часть, b — ставка за метр. Для покрытия длиной 10 м получим 2 + 0,12 × 10 = 3,2 единицы. Сумму снижений индекса делим на K. Чем выше S, тем больше эффект на единицу затрат. Это не смета.',
 'K is a relative cost, with fixed cost a and per-metre rate b. For 10 m of surface, 2 + 0.12 × 10 = 3.2 units. A higher S means more total ratio reduction per cost unit. This is not a budget.'],
 'a, b · kerb (1, 0) · surface (2, 0.12) · width (4, 0.2) · steps (20, 0.8) · incline (15, 0.6) · unknown (10, 0.2)',
 ['Зәңгәр нокталар — яңа бәйләнешләр. Аларны аерым, яңа парлар санын K га бүлеп тезәбез. Ике граф бер урынны төзәткәнче һәм төзәткәч күрсәтә. Юл мисалы бер парга карый.',
 'Малиновые номера — первые 10, оранжевые — 11–50, жёлтые — остальные сокращения. Когда пути не было, исходного индекса нет. Синие участки ранжируем отдельно по числу новых направленных пар / K. Графы показывают один участок до и после. Пример маршрута показывает максимальное сокращение в метрах или одну новую связь. Средние в карточке относятся к улучшенным парам. Эффекты ремонтов могут перекрываться.',
 'Pink marks the top ten, orange ranks 11–50, yellow the remaining improvements. Missing routes have no original ratio. Blue repairs rank separately by new ordered pairs / K. Graphs compare the same area before and after. Example paths show the greatest distance saving or one new connection. Means cover improved pairs. Repair benefits may overlap.']
],[
 ['Фатирлар саны һәм төзәтү чираты','Приоритет с учётом квартир','Apartment-weighted repairs'],
 ['Коляска белән йөрүче яки бала коляскасы кулланучы гаиләнең теләсә кайсы фатирда яшәү ихтималын бер үк дип алабыз. Кемнең кайда яшәвен белмибез. Йорттагы фатирлар санын картадагы барлык керү урыннарына тигез бүләбез.',
 'Считаем, что в каждой квартире с одинаковой вероятностью живут люди, которые пользуются инвалидной или детской коляской. Адреса таких семей нам неизвестны. Число квартир делим поровну между всеми отмеченными входами дома.',
 'We assume the same probability of wheelchair or stroller use in every apartment. We have no personal occupancy data. Divide each building’s apartments equally among all mapped entrances.'],
 ['Башта Codificator адресын һәм йортның картадагы урынын тикшерәбез. Фатирлар саны билгесез булса яки адрес туры килмәсә, OSM building:flats мәгълүматын кулланабыз. Ике чыганактагы саннар кушылмый. Картада керү урыны булмаган йортлар исәпкә керми.',
 'Сверяем адрес и положение дома из Codificator с картой. Если число квартир пропущено или дом не удалось однозначно сопоставить, берём building:flats из OSM. Значения двух источников для одного дома не складываем. Дома без входов в графе не участвуют.',
 'We check the address and location of each Codificator building. For missing counts or uncertain matches we fall back to OSM building:flats. Counts for one building are never added across sources. Buildings without mapped entrances are excluded.'],
 'w(A) = F / N     ·     120 ÷ 4 = 30\nSᶠ = Σ w(A) × (C − C′) / W / K',
 ['A → B юлы өчен A өлешен генә алабыз. B кибет тә була ала. Җәяү 400 м булса, коляска белән юл 800 метрдан 500 метрга калса, K = 5 булганда бу юл 30 × 0,75 / 5 = 4,5 балл бирә.',
 'Для пути A → B берём вес только входа A. В точке B может быть магазин. Допустим, пешком до него 400 м, а путь на коляске сократится с 800 до 500 м. При затратах 5 вклад этого пути составит 30 × (800 − 500) / 400 / 5 = 4,5 балла. Обратный путь считаем отдельно.',
 'Only the origin A counts for A → B. B may be a shop. For a 400 m walk and a wheelchair route shortened from 800 to 500 m at cost 5, this contributes 30 × (800 − 500) / 400 / 5 = 4.5 points. The reverse trip is separate.'],
 'S⁺ = Σ w(A) / K',
 ['Башта юлны кыскарткан урыннар, аннары яңа юл ачканнары килә. Мәгълүмат җитмәгән урыннар исемлек ахырында. OSM building:flats яки Codificator кулланыла. Фатирлар саны билгесез булса, бу керү урыны юлның ахыры була ала.',
 'Сначала идут сокращения обхода, затем новые связи по сумме весов отправлений на единицу затрат. При равенстве сохраняем порядок по сети. В конце списка — участки без измеримого веса. В карточке рядом с местом указан балл. Сравнивайте места, шкалы баллов различаются. Источник указан у входа. При отсутствии числа квартир вход остаётся возможной целью. Это модель спроса, один и тот же вход участвует во многих маршрутах.',
 'Shorter routes rank first, then new connections by summed origin weights per cost. Ties keep network order. Sites with no measured weight appear last. Each rank is followed by its score. Compare ranks across modes because the score units differ. The entrance card gives the data source. Unknown origins remain destinations. Each entrance can contribute to multiple routes.']
]];
function openGuide(){
 hideProbe();
 const root=el('chapters'),i=languages.indexOf(lang);
 root.replaceChildren();
 for(const [title,...rows] of chapters){
  const section=document.createElement('details');
  section.open=!root.childElementCount;
  const heading=document.createElement('summary');
  heading.textContent=title[i];section.append(heading);
  for(const row of rows){
   if(row==='OSM'){
    for(const [address,node,path,stairs] of [['Волгоградская, 47',9793506880,1068134199,1068134200],['Николая Ершова, 65',9801304985,1068488033,1068488031]]){
     const line=document.createElement('p');line.append(address+' · ');
     for(const id of ['node/'+node,'way/'+path,'way/'+stairs]){
      const a=document.createElement('a');a.href='https://www.openstreetmap.org/'+id;a.target='_blank';a.rel='noopener';a.textContent=id;line.append(a,' ');
     }
     section.append(line);
    }
   }else{
    const item=document.createElement(Array.isArray(row)?'p':'code');
    item.textContent=Array.isArray(row)?row[i]:row;section.append(item);
   }
  }
  const chapter=root.childElementCount;
  section.dataset.chapter=chapter;
  section.ontoggle=()=>drawExample(section);
  root.append(section);
 }
 el('guide').showModal();drawOpenExamples();el('guide').scrollTop=0;
}
el('openGuide').onclick=openGuide;

let guideBase;
function drawOpenExamples(){
 if(!el('guide').open||!guideBase)return;
 if(!details||!guideBase[5].length){
  Promise.all([loadDetails(),loadPaths()]).then(()=>{if(details&&guideBase[5].length)drawOpenExamples()});
  return;
 }
 el('chapters').querySelectorAll('details[open]').forEach(drawExample)}
function drawExample(section){
 if(!guideBase||!details||!guideBase[5].length||!section.open||!section.isConnected||section.querySelector('figure'))return;
 const chapter=Number(section.dataset.chapter);
 if(![0,2,3,5,10].includes(chapter))return;
 if(chapter===5&&pyramid){
  const o=byId.get('node:2318663951');if(!o)return;
  const parts=missingParts(o.x-7000,o.y-7000,o.x+7000,o.y+7000);
  if(parts.length){Promise.all(parts.map(loadPart)).then(()=>drawExample(section)).catch(()=>{failed=true;message()});return}
 }
 const tr=(tt,ru,en)=>({tt,ru,en})[lang];
 const fig=document.createElement('figure'),cap=document.createElement('figcaption');
 section.querySelector('summary').after(fig);
 const site=data.points.find(o=>o.id==='475579796-56861'),route=site&&details.routes[site.id];
 if(!route&&[0,3,10].includes(chapter)){fig.remove();return}
 const old=route&&decodeLine(route.before),now=route&&decodeLine(route.after);
 const red='#b83223',green='#00725e',ink='#173f3e',purple='#6937ae';
 const lineName=tr('Туры ара','По прямой','Direct distance');
 const dist=m=>fmt(Math.round(m))+' '+t('meter');
 function bars(rows){
  const max=Math.max(...rows.map(a=>a[1]));
  const list=document.createElement('div');list.className='bars';
  for(const [name,v,color,unit] of rows){
   const bar=document.createElement('div');
   bar.style.width=v/max*100+'%';bar.style.background=color;
   list.append(name+' · '+(unit?dist(v):fmt(v)),bar);
  }
  fig.append(list);
 }
 function switcher(keys,draw){
  const group=document.createElement('div');group.className='modes';
  fig.prepend(group);
  function update(k){
   for(const b of group.children)b.setAttribute('aria-pressed',String(k===b.value));
   draw(k);
  }
  for(const k of keys){
   const btn=document.createElement('button');btn.value=k;btn.textContent=t(k);
   btn.onclick=()=>update(k);group.append(btn);
  }
  update(keys[0]);
 }
 if(chapter===3){
  const d=map.distance(now[0],now.at(-1));
  bars([[lineName,d,ink,true],[t('before'),route.oldM,red,true],[t('after'),route.newM,green,true]]);
  cap.textContent=tr('Карбышева урамы, 50 → 58А. Туры ара белән чагыштырганда','Карбышева, 50 → 58А. Индекс к прямой','Karbysheva 50 → 58A. Ratio to direct distance')+' · '+fmt(route.oldM/d)+' × → '+fmt(route.newM/d)+' ×. '+tr('Өстәмә юл','Перепробег относительно прямой','Extra distance over the direct line')+' · '+dist(route.oldM-d)+' → '+dist(route.newM-d)+'.';
 }else{
  const canvas=document.createElement('canvas');fig.append(canvas);
  const w=canvas.width=720,h=canvas.height=chapter===0?470:366,g=canvas.getContext('2d');
  const door=points.find(o=>o.id==='node:2318663951');
  if(!door&&(chapter===5||chapter===2)){fig.remove();return}
  const center=chapter===0?L.latLngBounds(old.concat(now)).getCenter():chapter===10?[site.lat,site.lon]:[door.lat,door.lon];
  const z=chapter===0?15:chapter===10?18:chapter===2?12:16;
  const origin=map.project(center,z).subtract([w/2,h/2]).round();
  const xy=ll=>map.project(ll,z).subtract(origin);
  function background(){
   paintBase(canvas,{x:origin.x/256,y:origin.y/256,z},guideBase);
   g.fillStyle='#ffffff42';g.fillRect(0,0,w,h);
  }
  function path(points,color,width,dashes=[]){
   g.beginPath();
   points.forEach((ll,i)=>{const a=xy(ll);if(i)g.lineTo(a.x,a.y);else g.moveTo(a.x,a.y)});
   g.setLineDash(dashes);g.strokeStyle=color;g.lineWidth=width;g.stroke();g.setLineDash([]);
  }
  function marker(ll,text,color){
   const a=xy(ll);
   g.beginPath();g.arc(a.x,a.y,16,0,Math.PI*2);g.fillStyle=color;g.fill();
   g.lineWidth=2;g.strokeStyle='white';g.stroke();
   g.textAlign='center';g.fillStyle='white';g.font='bold 19px sans-serif';g.fillText(text,a.x,a.y+7);
  }
  function label(x,y,text,color){
   g.textAlign='left';g.font='bold 19px sans-serif';
   g.fillStyle='white';g.fillRect(x,y,g.measureText(text).width+20,31);
   g.fillStyle=color;g.fillText(text,x+10,y+22);
  }
  function credit(){
   g.textAlign='right';g.font='14px sans-serif';g.fillStyle='#ffffffdf';g.fillRect(w-222,h-23,222,23);
   g.fillStyle=ink;g.fillText('© OpenStreetMap contributors',w-6,h-6);
  }
  if(chapter===0){
   switcher(['both','before','after'],mode=>{
    background();
    if(mode!=='after'){path(old,'white',10);path(old,red,6)}
    if(mode!=='before'){
     path(now,'white',10);path(now,green,6);
     for(const a of route.fix)path(decodeLine(a),'#ffae00',10);
    }
    marker(now[0],'A',ink);marker(now.at(-1),'B',ink);
    if(mode!=='after')label(12,12,t('before')+' · '+dist(route.oldM),red);
    if(mode!=='before')label(12,50,t('after')+' · '+dist(route.newM),green);
    credit();
   });
   cap.textContent=tr('Карбышева урамы, 50 (A) → 58А (B). Кызыл — хәзерге юл, яшел — төзәткәннән соңгы юл, сары — төзәтәсе урын. Юлның кыскаруы','Карбышева, 50 (A) → 58А (B). Красный путь доступен в модели сейчас, зелёный появится при устранении барьера на жёлтом участке. Сокращение пути','Karbysheva 50 (A) → 58A (B). Red is the current modelled path. Green would become possible by fixing the yellow section. Distance saved')+' · '+dist(route.oldM-route.newM)+' ('+fmt(Math.round(1000*(1-route.newM/route.oldM))/10)+' %). POTENTIAL · № '+site.rank+'.';
  }else if(chapter===2){
   background();
   const r=2000*2**z/88000;
   const neighbor=points.filter(o=>Math.abs(o.lat-door.lat)<.001&&o.lon>door.lon).sort((a,b)=>Math.abs(a.lon-door.lon-.025)-Math.abs(b.lon-door.lon-.025))[0];
   if(!neighbor){fig.remove();return}
   const centers=[center,[neighbor.lat,neighbor.lon]];
   centers.forEach((ll,i)=>{
    const a=xy(ll);g.beginPath();g.arc(a.x,a.y,r,0,Math.PI*2);
    g.fillStyle=i?'#6937ae29':'#00725e29';g.fill();g.lineWidth=3;g.strokeStyle=i?purple:green;g.stroke();
   });
   for(const o of points){
    const a=xy([o.lat,o.lon]);if(a.x<0||a.x>w||a.y<0||a.y>h)continue;
    const n=centers.filter(ll=>map.distance(ll,[o.lat,o.lon])<=2000).length;
    g.fillStyle=n===2?'#a3371a':n?'#164d4780':'#74787835';g.fillRect(a.x-1,a.y-1,2,2);
   }
   centers.forEach((ll,i)=>marker(ll,i?'B':'A',i?purple:green));
   label(12,12,'R = 2 '+t('km'),ink);credit();
   cap.textContent=tr('Ике түгәрәккә дә кергән керү урыннары кызыл белән күрсәтелгән.','Красные точки — входы, попавшие в оба окна. Каждый участвует в расчёте от A и отдельно от B.','Red entrances belong to both windows. Each contributes separately to the calculations from A and B.');
  }else if(chapter===5){
   switcher(['detours','gapRate'],mode=>{
    background();
    for(let x=0;x<w;x+=256)for(let y=0;y<h;y+=256){
     const c=tile();
     heatTile(c,{z,x:(origin.x+x)/256,y:(origin.y+y)/256},'POTENTIAL','elbow_walk',mode==='detours'?'red':'purple');
     g.drawImage(c,x,y);
    }
    marker(center,'A',ink);label(12,12,mode==='detours'?fmt(door.POTENTIAL.meanDisabilityToWalk)+' ×':fmt(Math.round(1000*door.POTENTIAL.accessibilityGapPairs/door.POTENTIAL.walkingReachablePairs)/10)+' %',ink);credit();
   });
   cap.textContent=tr('A — Волгоград урамы, 3. Саннар бер керү урынына карый, төсләргә күрше нокталар да тәэсир итә.','A — Волгоградская, 3. Числа относятся к входу A. На заливку вокруг него влияют и соседние входы.','A marks 3 Volgogradskaya. Figures refer to A alone. Nearby entrances also contribute to the shading.')+' POTENTIAL.';
  }else{
   const fix=route.fix.map(decodeLine);
   switcher(['before','after'],mode=>{
    background();
    for(const a of route.network)path(decodeLine(a),'#44636e',3);
    for(const a of fix){
     path(a,mode==='before'?red:green,7,mode==='before'?[6,7]:[]);
    }
    marker(fix[0][0],'u',ink);marker(fix.at(-1).at(-1),'v',ink);
    label(12,12,'№ '+site.rank+' · '+dist(site.length),ink);credit();
   });
   cap.textContent=tr('Өзек сызык — коляска белән үтеп булмаган баскыч. Яшел сызык — төзәткәннән соңгы юл.','Увеличенный фрагмент примера с Карбышева. Пунктиром показана лестница, исключённая из графа коляски. Зелёная линия моделирует доступный проход после ремонта.','Detail of the Karbysheva example. Dashed stairs are excluded from the wheelchair graph. Green models the connection after repair.');
  }
 }
 fig.append(cap);
}
