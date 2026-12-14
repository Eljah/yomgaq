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
 'Радиус пятна R около 500 или 55 м. В пикселях берём максимум из 2,5 и R × 2ᶻ / 88 000, где z — масштаб. Вклад входа на расстоянии r убывает к краю пятна. Входы за краем тайла тоже участвуют. Окно маршрутов остаётся 2 км.',
 'The visual radius R is about 500 or 55 m. Pixel radius is max(2.5, R × 2ᶻ / 88,000) at zoom z. Influence falls with distance r and includes entrances across tile edges. Routing still uses 2 km.'],
 'q = (r / R)²\nw = (1 − q)² / (0.025 + q)   [q < 1]\nX = Σ(w × x) / Σw    k = min(1, Σw / 3)',
 ['Һәр төс аерым исәпләнә. Радиустан читтә авырлык нуль. X — индексның яки өзеклек өлешенең үлчәүле уртачасы. k читтә төсне йомшарта. α — үтә күренмәүчәнлек.',
 'Вне круга вес нулевой. X — взвешенное среднее индексов или долей входов, отдельно по каждому показателю. Нулевые доли учитываются. Для серого берём только вес серых входов. Коэффициент k смягчает края. α — непрозрачность.',
 'Outside the circle weight is zero. X averages entrance ratios or fractions independently, including zero fractions. Grey uses only grey weights. k softens the edges. α is opacity.'],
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
]];
function openGuide(){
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
  root.append(section);
 }
 el('guide').showModal();el('guide').scrollTop=0;
}
el('openGuide').onclick=openGuide;

