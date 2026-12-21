'use strict';
const $=id=>document.getElementById(id),params=new URLSearchParams(location.search);
const dict={
tt:{title:'Җәяүле кичүләре',brand:'КИЧҮ',unnamed:'Исемсез юл',network:'Тикшерелгән юл күчәрләренең гомуми озынлыгы',within:'Чик эчендә',roadClass:'Юл төре',gradeOnly:'Магистраль: җәяүле юл кичүләре аерым тикшерелә',partial:'Карта чигенә кадәр генә исәпләнде; озынлыкның түбән чиге',routeLength:'Кичүсез тулы юл озынлыгы',edgeLength:'Әлеге кисемтә озынлыгы',routeNames:'Юллар',network_end:'Тикшерелгән челтәрнең очы',boundary:'Карта чиге',junction:'Юл чаты',limited:'Катлаулы графта эзләү чикләнгән; табылган озынлык — түбән бәя',filter:'Исәпләү көйләүләре',limit:'Чик ара, м',metric:'Күрсәткеч',length:'Ара озынлыгы',excess:'Чиктән артык озынлык',missing:'Өстәмә кичүләр (якынча)',uncertain:'Карта чигенә кадәрге юлларны күрсәтергә',short:'Чиктән кыскарак араларны күрсәтергә',base:'Нигез картасы',result:'Чиктән артык кисемтәләр',axes:'Кисемтәләр саны',axisKm:'Кисемтәләр озынлыгы',corridors:'Табылган юл үрнәкләре',corridorKm:'Иң озын юл',low:'Түбән',high:'Югары',grey:'Соры — карта чигендә генә. Өзек сызык — чиккә кадәрге юл, чикләнгән эзләү яки аерым тикшерү. Кисемтәгә баскач бөтен юл күренә.',streets:'Озын аралы урамнар',reset:'Бөтен карта',methods:'Исәпләү ысулы һәм чикләүләр',download:'GeoJSON күчереп алу',loading:'Исәпләү нәтиҗәләре йөкләнә…',unavailable:'Яңа OSM нәтиҗәләре әлегә бастырылмаган.',source:'OSM мәгълүматы',m:'м',km:'км',side:'Тротуар билгеләре',junctions:'Юл чатлары',begin:'Араның башы',end:'Араның ахыры',node:'OSM кичү төене',snap:'Якын кичү төене',marked_way:'Билгеләнгән кичү сызыгы',grade_candidate:'Төрле биеклектәге мөмкин кичү',unknown:'Билгесез',method1:'Sidewalk картасы белән бер үк чикләрдәге автомобиль юллары тикшерелә. Ике яклы residential юл гадәти урам билгеләре булса (ике яки күбрәк хәрәкәт полосасы, шәһәр тизлеге кимендә 30 км/сәг йә билгеләнгән тротуар), исәпкә алына. Шул ук урамның OSM билгеләре тулы булмаган тоташ кисемтәләрен дә кертәбез. Ачыктан-ачык торак зонасын, тизлеге 20 км/сәг кә кадәр булган юлларны әлеге билге буенча кертмибез; гадәти ике яклы service һәм living_street юлларын уртак киңлек дип саныйбыз. Бер яклы җирле һәм ачыктан-ачык чикләнгән юлларны, исемсез юлларны да кертәбез. Юллар уртак OSM төеннәрендә кушыла; башка урамга борылырга мөмкин. Юл чатлары автомат рәвештә кичү саналмый.',method2:'Кичү — юлдагы OSM crossing төене яки 3 м эчендәге иң якын төен, шулай ук шул ук дәрәҗәдәге билгеләнгән аркылы кичү. Күпер һәм тоннельләр аерым мөмкин кичү дип билгеләнә. 5 м эчендәге билгеләр кушыла.',method3:'Җәяүле кичүе — юлның чиге; аның аша эзләү дәвам итми. Кичү булмаса, тикшерелгән челтәрнең очына кадәр барабыз. Исеме үзгәргәндә ара өзелми. Кисемтәгә бер тапкыр гына физик озынлыгы языла.',method4:'Графта бер төенне кабат үтмибез, калдырылган OSM юлына кабат кермибез. Катлаулы цикллы өлешләрдә эзләү 5 км һәм исәпләү бюджеты белән чикләнә; табылган юл — түбән бәя. Кисемтәгә баскач, аның тулы юлы күрсәтелә.',method5:'200–800 м — чагыштыру чикләре. OSM highway классы рәсми норматив категория түгел. Карта юридик хокук бозуларны расламый; урыннарны тикшерергә кирәк.'},
ru:{title:'Пешеходные переходы',brand:'КИЧҮ',unnamed:'Без названия',network:'Общая длина исследуемых осей',within:'В пределах порога',roadClass:'Тип дороги',gradeOnly:'Скоростная дорога: только отдельная оценка пересечений',partial:'Маршрут доходит до границы карты; длина — нижняя оценка',routeLength:'Длина всей цепочки без переходов',edgeLength:'Длина данного фрагмента',routeNames:'Улицы в цепочке',network_end:'Конец исследуемой дорожной сети',boundary:'Граница карты',junction:'Перекрёсток',limited:'Поиск в сложном графе ограничен; найденная длина — нижняя оценка',filter:'Параметры расчёта',limit:'Предельный интервал, м',metric:'Показатель',length:'Длина промежутка',excess:'Превышение порога',missing:'Расчётный дефицит в цепочке',uncertain:'Показать цепочки до границы карты',short:'Показать интервалы в пределах порога',base:'Карта-подложка',result:'Участки с превышением порога',axes:'Физических фрагментов',axisKm:'Длина без повторов',corridors:'Цепочек-примеров',corridorKm:'Максимум цепочки',low:'Низкий',high:'Высокий',grey:'Цвет — длина всей найденной цепочки без переходов. Серый — только у границы карты. Пунктир — граница, ограниченный поиск или специальная проверка. Нажмите фрагмент, чтобы выделить цепочку.',streets:'Улицы с длинными интервалами',reset:'Вся карта',methods:'Методика и ограничения',download:'Скачать GeoJSON',loading:'Загружаются результаты расчёта…',unavailable:'Свежие результаты OSM ещё не опубликованы.',source:'Снимок OSM',m:'м',km:'км',side:'Признаки тротуара',junctions:'Перекрёстки внутри',begin:'Начало интервала',end:'Конец интервала',node:'Узел перехода OSM',snap:'Ближайший узел перехода',marked_way:'Линия размеченного перехода',grade_candidate:'Возможный разноуровневый переход',unknown:'Неизвестно',method1:'Проверяем автомобильные дороги точно в границах карты sidewalk. Двусторонние residential включаем, если есть признаки обычной улицы: от двух полос, городская скорость от 30 км/ч или отмеченный тротуар. Включаем и связанные фрагменты той же улицы с неполными тегами. Явно жилые зоны и участки со скоростью до 20 км/ч не включаем по этому признаку; обычные двусторонние service и living_street по-прежнему считаем совместным пространством. Включаем также однонаправленные местные, явно ограниченные дороги, unclassified, магистрали и съезды, в том числе без названия. Соединяем линии всех исследуемых дорог по общим узлам OSM; цепочки могут поворачивать на другие улицы, включая боковые. Сам по себе перекрёсток переходом не считается.',method2:'Переход — узел highway=crossing на дороге или ближайший узел в пределах 3 м, а также явно отмеченная поперечная линия перехода на одном уровне. Мосты и тоннели пешеходных путей учитываем как возможные разноуровневые переходы. События ближе 5 м объединяются.',method3:'Переход останавливает цепочку; перекрёсток без перехода — нет. Если перехода нет, продолжаем до конца исследуемой сети. Один физический фрагмент может входить в несколько цепочек: цвет показывает максимальную найденную длину, в статистике длина фрагмента суммируется один раз.',method4:'Не повторяем узлы и не возвращаемся на уже оставленный OSM way. В сильно разветвлённых/циклических компонентах поиск ограничен бюджетом и длиной 5 км для циклического графа; длинные найденные пути — нижние оценки, не доказательство абсолютного максимума. При нажатии выделяется вся цепочка.',method5:'200–800 м — сценарии сравнения. Класс highway не равен официальной категории дороги. Карта не доказывает юридическое нарушение; требуется проверка на месте.'},
en:{title:'Pedestrian crossings',brand:'KİÇÜ',unnamed:'Unnamed road',network:'Total assessed road-axis length',within:'Within threshold',roadClass:'Road class',gradeOnly:'Motorway: evaluate grade-separated links separately',partial:'Route reaches map boundary; length is a lower bound',routeLength:'Length of entire crossing-free route',edgeLength:'Length of this physical edge',routeNames:'Streets on route',network_end:'End of assessed road network',boundary:'Map boundary',junction:'Junction',limited:'Search in complex graph is bounded; found length is a lower bound',filter:'Analysis settings',limit:'Maximum interval, m',metric:'Metric',length:'Gap length',excess:'Excess over threshold',missing:'Estimated crossings for route',uncertain:'Show routes reaching the map boundary',short:'Show intervals within threshold',base:'Basemap',result:'Edges above threshold',axes:'Physical edges',axisKm:'Unique edge length',corridors:'Witness routes',corridorKm:'Longest route',low:'Low',high:'High',grey:'Color represents the entire crossing-free route. Grey only at the map boundary. Dashed: boundary, bounded search or special review. Click an edge to highlight its route.',streets:'Streets with long gaps',reset:'Entire map',methods:'Methods and limitations',download:'Download GeoJSON',loading:'Loading calculation results…',unavailable:'Fresh OSM results have not been published yet.',source:'OSM snapshot',m:'m',km:'km',side:'Sidewalk evidence',junctions:'Internal junctions',begin:'Gap start',end:'Gap end',node:'OSM crossing node',snap:'Nearby crossing node',marked_way:'Tagged crossing way',grade_candidate:'Potential grade-separated crossing',unknown:'Unknown',method1:'Motor roads in exactly the sidewalk map extent. Two-way residential roads are included when there is evidence of an ordinary street: at least two lanes, urban speed of at least 30 km/h, or a tagged sidewalk. Connected segments of the same street with incomplete tags are also included. Explicit living zones and roads with speeds up to 20 km/h are not included by this extension. Ordinary two-way service and living_street roads remain shared space; one-way or explicitly restricted local roads, unclassified roads, major roads and ramps are included, even unnamed. Connect all assessed roads at shared OSM nodes; routes may turn into another street. Junctions alone are not crossings.',method2:'Use highway=crossing nodes on the road or nearest within 3 m, plus explicitly tagged transverse crossing ways at the same level. Pedestrian bridges and tunnels count as potential grade-separated crossings. Events within 5 m are merged.',method3:'A crossing stops a route; an unmarked junction does not. Continue to the end of the assessed network when no crossing exists. A physical edge may occur in many routes: its color uses the longest found route, and its length is counted once.',method4:'A route never revisits a vertex or returns to an OSM way it left. Complex cyclic components use a search budget and 5 km exploration limit; found routes are lower bounds, not guaranteed exact maxima. Click an edge to highlight the whole route.',method5:'200–800 m are comparison thresholds. OSM highway classes are not formal street classifications. The map does not establish legal violations; field verification is required.'}
};
Object.assign(dict.ru,{within:'Соответствует порогу',result:'Не соответствует порогу',excess:'Превышение порога',grey:'Зелёный — длина цепочки не превышает выбранный порог; тёмно-красный — превышает. Выбранная проблемная цепочка — ярко-красная, нажатый фрагмент толще. Серые линии относятся к подложке OSM (в том числе метро). Нажмите любой фрагмент: подсветится вся цепочка и откроются её метаданные. Жёлтые точки — места разреза графа переходами; пустые жёлтые кружки — возможные разноуровневые переходы.',method2:'Переход — узел highway=crossing или явно отмеченная поперечная линия. Возможные разноуровневые переходы отмечаются в метаданных. Платформы и внутренние пути метро исключаются из анализа.',method4:'Не повторяем узлы и не возвращаемся на уже оставленный OSM way. Полный перебор без ограничения 5 км. Между любыми двумя узлами одного размеченного кольца не допускаем крюк, превосходящий кратчайшую связь внутри этого кольца без переходов. Не суммируем перекрывающиеся продольные отрезки встречных проезжих частей одной улицы (одноимённые близкие параллельные линии с противоположным направлением движения). Обычные повороты и неперекрывающиеся участки сохраняются. Ограничения у границы карты указаны в метаданных.',method5:'Выбранный порог применяется ко всем расчётным участкам для сравнения. СП 42.13330.2026, пп. 8.105–8.106 отсылает к СП 396.1325800.2018. Нормы зависят от официальной категории дороги и условий применения; зелёный означает соответствие выбранному порогу по данным OSM, не юридическую сертификацию.'});
Object.assign(dict.tt,{within:'Чиккә туры килә',result:'Чиккә туры килми',excess:'Чиктән артык озынлык',grey:'Яшел — кичүсез юл озынлыгы сайланган чиктән артмый; куе кызыл — арта. Сайланган проблемалы юл — ачык кызыл, басылган кисемтә калынрак. Соры сызыклар OSM нигез картасына карый (метро да). Кисемтәгә баскач тулы юл һәм мәгълүмат күренә. Сары нокталар — кичүләр белән граф өзелгән урыннар; буш сары түгәрәкләр — төрле биеклектәге мөмкин кичүләр.',method2:'Кичү — highway=crossing төене яки билгеләнгән аркылы юл. Төрле биеклектәге мөмкин кичүләр мәгълүматта күрсәтелә. Метро платформалары һәм эчке юллары исәпкә алынмый.',method4:'Бер төенне кабат үтмибез, калдырылган OSM юлына кабат кермибез. 5 км чиге юк. Билгеләнгән боҗраның ике төене арасында кичүсез иң кыска бәйләнештән озынрак әйләнеп узу исәпкә алынмый. Бер үк урамның капма-каршы юнәлештәге, буйга туры килгән параллель юл өлешләрен бер юлда ике тапкыр санамыйбыз. Гадәти борылышлар һәм буйга туры килмәгән кисемтәләр саклана. Карта чигендәге чикләүләр мәгълүматта күрсәтелә.',method5:'Сайланган чик барлык кисемтәләргә чагыштыру өчен кулланыла. СП 42.13330.2026, 8.105–8.106 пунктлары СП 396.1325800.2018 таләпләренә сылтый. Нормалар рәсми юл төренә һәм шартларга бәйле; яшел төс OSM мәгълүматы буенча сайланган чиккә туры килүне генә белдерә.'});
Object.assign(dict.en,{within:'Within threshold',result:'Exceeds threshold',excess:'Excess over threshold',grey:'Green: the crossing-free route does not exceed the selected threshold. Dark red: exceeds the threshold. The selected problem route is bright red; the clicked edge is thicker. Grey lines belong to the OSM basemap (including metro). Click any edge to highlight the entire route and open its metadata. Yellow dots mark graph cuts at crossings; hollow yellow circles mark potential grade-separated crossings.',method2:'Crossings use highway=crossing nodes or explicitly tagged transverse ways. Potential grade-separated crossings are marked in metadata. The analysis excludes station platforms and indoor metro paths.',method4:'Never revisit a vertex or return to an OSM way already left. Exhaustive search without the 5 km cutoff. Between two nodes of the same mapped roundabout, a detour longer than the local crossing-free shortest connection is excluded. Overlapping longitudinal portions of opposing carriageways of the same street are not counted twice in one route. Normal turns and non-overlapping portions remain eligible. Map-boundary limitations are marked in metadata.',method5:'The selected threshold is applied to every assessed edge for comparison. SP 42.13330.2026, 8.105–8.106 refers to SP 396.1325800.2018. Standards depend on formal road categories and conditions; green means the selected threshold is met in OSM data, not certified legal compliance.'});
Object.assign(dict.ru,{crossingsLayer:'Переходы (при приближении)',crossingCut:'Пешеходный переход',gradeCut:'Возможный разноуровневый переход',routeFragments:'Фрагментов в цепочке'});
Object.assign(dict.tt,{crossingsLayer:'Кичүләр (зурайтканда)',crossingCut:'Җәяүле кичүе',gradeCut:'Төрле биеклектәге мөмкин кичү',routeFragments:'Юлдагы кисемтәләр саны'});
Object.assign(dict.en,{crossingsLayer:'Crossings (when zoomed in)',crossingCut:'Pedestrian crossing',gradeCut:'Potential grade-separated crossing',routeFragments:'Fragments in route'});
Object.assign(dict.ru,{cityDeficit:'Общегородская недообеспеченность',proposalLayer:'Возможные новые переходы',proposalBudget:'Количество новых переходов в плане',threshold:'Порог',before:'Сейчас',after:'После',gain:'Улучшение',proposalLegend:'Синие точки — выбранные для плана переходы; пустые синие — остальные кандидаты. Жёлтые — существующие переходы. Цвет дорог показывает исходный расчёт.',downloadProposals:'Скачать предложения (GeoJSON)',priorityMethod:'Методика приоритизации',priorityExplanation:'Доля красной сети считается по физической длине без повторов. На каждом шаге выбираем один переход с наибольшим суммарным сокращением красной длины при шести порогах (равные веса), при равенстве — с наибольшим сокращением взвешенного дефицита. После выбора пересчитываем затронутую компоненту, не суммируем независимые эффекты. Показаны расчётные предложения, а не утверждённые места: проверяются подходы по OSM; сложные развязки, разделённые проезжие части и скоростные дороги исключены из автоматических предложений. Без обследования видимости, интенсивности движения и организации движения строить переходы нельзя. Порядок жадный, не гарантия глобального минимума.',priorityLoading:'Загружается расчёт приоритетов…',priorityUnavailable:'Расчёт приоритетов не опубликован или не совпадает со снимком дороги.',candidates:'Кандидатов',ranked:'В очереди',priorityRank:'Приоритет',marginal:'Сокращение красной длины после предыдущих шагов',unranked:'Вне рассчитанной очереди',unmarked_path:'Немаркированное пересечение пешеходной линии',paired_approaches:'Пешеходные подходы с двух сторон',approach_to_sidewalk:'Пешеходный подход к тротуару на другой стороне',evidence:'Признак',deficitIndex:'Взвешенный дефицит',pp:'п.п.',approach:'Пешеходный подход OSM',proposalBudgetAll:'Все рассчитанные переходы'});
Object.assign(dict.tt,{cityDeficit:'Шәһәр буенча кичүләр җитешмәве',proposalLayer:'Мөмкин булган яңа кичүләр',proposalBudget:'Пландагы яңа кичүләр саны',threshold:'Чик',before:'Хәзер',after:'Соңыннан',gain:'Яхшыру',proposalLegend:'Зәңгәр нокта — планга кергән кичү; буш зәңгәр нокта — калган урыннар. Сары — булган кичү. Юл төсләре башлангыч исәпне күрсәтә.',downloadProposals:'Тәкъдимнәрне күчереп алу (GeoJSON)',priorityMethod:'Өстенлекләрне исәпләү ысулы',priorityExplanation:'Кызыл өлешнең озынлыгы кабатлаусыз исәпләнә. Һәр адымда алты чик буенча кызыл юлларның гомуми озынлыгын иң күп киметүче бер кичү сайлана (чикләрнең авырлыгы тигез); тигез очракта — үлчәнгән җитешмәү күрсәткече буенча. Һәр сайлаудан соң тиешле граф өлеше яңадан исәпләнә. OSM буенча тәкъдим ителгән урыннар гына; катлаулы юл чишелешләре, аерылган һәм тиз йөрешле юллар автоматик тәкъдимнәргә кертелми. Күрүчәнлек һәм хәрәкәт шартлары урында тикшерелергә тиеш. Эзлеклелек иң аз санны гарантияләми.',priorityLoading:'Өстенлекләр исәбе йөкләнә…',priorityUnavailable:'Өстенлекләр исәбе юк яки юл мәгълүматына туры килми.',candidates:'Урыннар',ranked:'Чиратта',priorityRank:'Өстенлек',marginal:'Алдагы адымнардан соң кызыл озынлык кимүе',unranked:'Исәпләнгән чиратка кермәгән',unmarked_path:'Билгеләнмәгән аркылы җәяүле юлы',paired_approaches:'Ике яктан җәяүле юллары',approach_to_sidewalk:'Каршы яктагы тротуарга җәяүле юлы',evidence:'Билге',deficitIndex:'Үлчәнгән җитешмәү',pp:'п.п.',approach:'OSM җәяүле юлы',proposalBudgetAll:'Барлык исәпләнгән кичүләр'});
Object.assign(dict.en,{cityDeficit:'Network-wide crossing deficit',proposalLayer:'Potential new crossings',proposalBudget:'New crossings in the plan',threshold:'Limit',before:'Now',after:'After',gain:'Gain',proposalLegend:'Filled blue points: planned crossings. Hollow blue: other candidates. Yellow: existing crossings. Road colours show the original result.',downloadProposals:'Download proposals (GeoJSON)',priorityMethod:'Prioritisation method',priorityExplanation:'Red share is measured by physical road length without duplicate counting. At each step select the crossing with the largest summed reduction in red length across six equally weighted thresholds; weighted deficit reduction breaks ties. Recalculate the affected component after each choice. These are desktop-screened OSM candidates, not approved construction sites. Complex interchanges, divided carriageways and high-speed roads are excluded from automatic proposals. Site checks of visibility, traffic and design are required. Greedy sequencing does not guarantee a global minimum.',priorityLoading:'Loading crossing priorities…',priorityUnavailable:'Priority analysis is not published or does not match this road snapshot.',candidates:'Candidates',ranked:'Ranked',priorityRank:'Priority',marginal:'Reduction in red length after preceding steps',unranked:'Outside the calculated sequence',unmarked_path:'Unmarked transverse pedestrian path',paired_approaches:'Pedestrian approaches on both sides',approach_to_sidewalk:'Pedestrian approach facing a sidewalk',evidence:'Evidence',deficitIndex:'Weighted deficit',pp:'pp',approach:'OSM pedestrian approach',proposalBudgetAll:'All ranked crossings'});
Object.assign(dict.ru,{priorityObjective:'По какому критерию строить очередь',allNorms:'Все шесть порогов (равные веса)',selectedNorm:'Только выбранный порог',objectiveNote:'Для отдельного порога максимизируется его собственное сокращение красной длины; другие пороги не должны ухудшиться.'});
Object.assign(dict.tt,{priorityObjective:'Чиратны исәпләү күрсәткече',allNorms:'Алты чик (тигез авырлык)',selectedNorm:'Сайланган чик кенә',objectiveNote:'Аерым чик өчен нәкъ шул чикнең кызыл озынлыгы иң күп кимергә тиеш; башка чикләр начараймаска тиеш.'});
Object.assign(dict.en,{priorityObjective:'Sequence objective',allNorms:'All six thresholds (equal weights)',selectedNorm:'Selected threshold only',objectiveNote:'For an individual threshold, maximise its own red-length reduction without worsening any other threshold.'});
Object.assign(dict.tt,{methodGraph:'Юл графы һәм кичүләр',methodMetrics:'Нормативлар һәм шәһәр күрсәткечләре',methodPriority:'Яңа кичүләрнең өстенлекләре',auditPriority:'Бу кандидатның исәбен карарга'});
Object.assign(dict.ru,{methodGraph:'Дорожный граф и поиск интервалов',methodMetrics:'Нормативы и городские метрики',methodPriority:'Приоритеты новых переходов',auditPriority:'Посмотреть расчёт этой точки'});
Object.assign(dict.en,{methodGraph:'Road graph and crossing-free intervals',methodMetrics:'Norms and network-wide metrics',methodPriority:'Priorities for new crossings',auditPriority:'Inspect this candidate’s calculation'});
Object.assign(dict.tt,{shared_node:'Юл белән уртак аркылы төен',siteUnsurveyed:'OSM геометриясе генә; урында тикшерелмәгән',geometryDistances:'Геометрик аралар',geometryAngles:'Килү почмаклары',terminalNodes:'Килү төеннәре',terminal:'Чын оч',street_corner:'Урам почмагы',street_branch:'Урам чатында тармак',approachKind:'Килү төре',streetJunction:'Урам чатындагы терәк төен',junctionDistance:'Юл буйлап чатка кадәр',paired_approaches:'Каршы яктагы ике юнәлешле килү',approach_to_sidewalk:'Тротуарга таба килү'});
Object.assign(dict.ru,{shared_node:'Общий поперечный узел тротуара и дороги',siteUnsurveyed:'Геометрия OSM; место не обследовано',geometryDistances:'Геометрические расстояния',geometryAngles:'Углы подходов',terminalNodes:'Узлы подходов',terminal:'Настоящий конец',street_corner:'Подтверждённый уличный угол',street_branch:'Подтверждённое ветвление у перекрёстка',approachKind:'Тип подхода',streetJunction:'Опорный уличный перекрёсток',junctionDistance:'Вдоль оси до перекрёстка',paired_approaches:'Два встречных направленных подхода',approach_to_sidewalk:'Направленный подход к встречному тротуару'});
Object.assign(dict.en,{shared_node:'Shared transverse road/path node',siteUnsurveyed:'OSM geometry only; not site-surveyed',geometryDistances:'Geometric distances',geometryAngles:'Approach angles',terminalNodes:'Approach nodes',terminal:'Actual terminal',street_corner:'Verified street corner',street_branch:'Verified street-junction branch',approachKind:'Approach type',streetJunction:'Supporting street junction',junctionDistance:'Along axis to junction',paired_approaches:'Two opposing directed approaches',approach_to_sidewalk:'Directed approach facing sidewalk'});
Object.assign(dict.tt,{residentialBasis:'Юлны челтәргә кертү дәлиле',lanes:'Ике яки күбрәк полоса',sidewalk_tag:'Юлның тротуар тегы',urban_speed:'Шәһәр тизлеге',sidewalk_geometry_tagged:'Аерым билгеләнгән тротуар',sidewalk_geometry_inferred:'Юл буйлап пешеход сызыгы (геометрия)',connected_street:'Шул ук урамның тоташ өлеше',supportLength:'Юл буйлап дәлилләнгән озынлык',taggedLength:'Тротуар дип билгеләнгән озынлык',continuousLength:'Иң озын өзлексез өлеш',crossingCorroboration:'Кичү төене белән расланган',sidewalkWay:'Пешеход сызыгы'});
Object.assign(dict.ru,{residentialBasis:'Основание включения улицы',lanes:'Две или более полосы',sidewalk_tag:'Тег тротуара на дороге',urban_speed:'Городской скоростной режим',sidewalk_geometry_tagged:'Отдельно размеченный тротуар',sidewalk_geometry_inferred:'Продольная пешеходная линия (геометрия)',connected_street:'Связанное продолжение той же улицы',supportLength:'Длина продольной поддержки',taggedLength:'Длина размеченного тротуара',continuousLength:'Наибольший непрерывный участок',crossingCorroboration:'Подтверждено узлом перехода',sidewalkWay:'Пешеходная линия'});
Object.assign(dict.en,{residentialBasis:'Street inclusion evidence',lanes:'Two or more lanes',sidewalk_tag:'Road sidewalk tag',urban_speed:'Urban speed regime',sidewalk_geometry_tagged:'Separately mapped sidewalk',sidewalk_geometry_inferred:'Longitudinal pedestrian line (geometry)',connected_street:'Connected continuation of same street',supportLength:'Longitudinal supported length',taggedLength:'Tagged sidewalk length',continuousLength:'Longest continuous run',crossingCorroboration:'Corroborated by crossing node',sidewalkWay:'Pedestrian way'});
Object.assign(dict.ru,{proposalLegend:'Синие точки — переходы в плане, пустые синие — следующие шаги очереди. На карте и в списке только точки на красных участках, улучшающие выбранный порог. Жёлтые — существующие переходы. Цвет дорог показывает исходный расчёт.',visiblePriorities:'Видно для выбранного порога',globalPlanNote:'Общая очередь и таблица учитывают все выбранные шаги. На карте и в списке скрыты шаги, не улучшающие текущий порог; поэтому возможны пропуски номеров.',severityGain:'Снижение взвешенного дефицита'});
Object.assign(dict.tt,{proposalLegend:'Зәңгәр нокталар — пландагы кичүләр, буш зәңгәр нокталар — чираттагы адымнар. Картада һәм исемлектә сайланган чикне яхшыртучы кызыл юлдагы нокталар гына. Сары — булган кичүләр. Юл төсләре башлангыч исәпне күрсәтә.',visiblePriorities:'Сайланган чик өчен күрсәтелә',globalPlanNote:'Гомуми чират һәм җәдвәл барлык сайланган адымнарны исәпкә ала. Картада һәм исемлектә бу чикне яхшыртмаган адымнар яшерелә; номерлар арасында бушлык булырга мөмкин.',severityGain:'Үлчәнгән җитешмәү кимүе'});
Object.assign(dict.en,{proposalLegend:'Filled blue points: planned crossings. Hollow blue: subsequent ranked steps. Only points on red roads improving the selected threshold appear on the map and list. Yellow: existing crossings. Road colours show the original result.',visiblePriorities:'Visible for selected threshold',globalPlanNote:'The joint sequence and table include all chosen steps. The map and list hide steps with no benefit for the current threshold, so rank numbers may skip.',severityGain:'Weighted deficit reduction'});
Object.assign(dict.ru,{objectiveNote:'Очередь максимизирует уменьшение красной длины за вычетом двустороннего штрафа за слишком короткие интервалы.',splitLengths:'Интервалы после разреза',pressureLengths:'Расчётные длины с обеих сторон',beforeSplit:'Интервал перед разрезом',balancePenalty:'Штраф за короткие интервалы',adjustedGain:'Целевой балл',globalPlanNote:'Общая очередь и таблица учитывают все выбранные шаги. На карте скрыты точки с отрицательным баллом или без улучшения выбранного порога; номера могут идти с пропусками.'});
Object.assign(dict.tt,{objectiveNote:'Чират кызыл озынлык кимүеннән артык кыска аралар өчен ике яклы штрафны алып исәпләнә.',splitLengths:'Бүлгәннән соң аралар',pressureLengths:'Ике яктагы исәп аралары',beforeSplit:'Бүлгәнче ара',balancePenalty:'Кыска аралар өчен штраф',adjustedGain:'Максат баллы',globalPlanNote:'Гомуми чират һәм җәдвәл барлык сайланган адымнарны исәпкә ала. Картада тискәре балллы яки бу чикне яхшыртмаган нокталар яшерелә.'});
Object.assign(dict.en,{objectiveNote:'The sequence maximises reduction of red length minus a two-sided short-interval penalty.',splitLengths:'Intervals after split',pressureLengths:'Effective two-sided distances',beforeSplit:'Interval before split',balancePenalty:'Short-interval penalty',adjustedGain:'Objective score',globalPlanNote:'Joint totals include the whole chosen prefix. Points with negative scores or no improvement at the selected threshold are hidden; ranks can skip.'});
Object.assign(dict.ru,{priorityExplanation:'На каждом шаге моделируется новый разрез, затем из сокращения красной длины вычитается двусторонний квадратичный штраф за слишком короткие интервалы. При равенстве — сокращение взвешенного дефицита. Переходы проверяются по OSM, но требуют обследования на месте. Жадная очередь не гарантирует глобальный оптимум.'});
Object.assign(dict.tt,{priorityExplanation:'Һәр адымда яңа бүленеш исәпләнә; кызыл озынлык кимүеннән кыска аралар өчен ике яклы квадрат штраф алына. Тигез очракта үлчәнгән җитешмәү карала. Урыннар OSM буенча тәкъдим ителә һәм кырда тикшерелергә тиеш.'});
Object.assign(dict.en,{priorityExplanation:'Each step simulates one cut and subtracts a bilateral quadratic short-interval penalty from red-length reduction. Weighted deficit breaks ties. OSM-screened sites require field surveys. Greedy sequencing does not prove global optimality.'});
Object.assign(dict.ru,{corridors:'Уникальных интервалов-свидетелей',corridorKm:'Самый длинный интервал',streets:'Длиннейшие интервалы без переходов',intervalListNote:'До 15 отдельных маршрутов, по убыванию длины. Одинаковые цепочки не повторяются.',splitPreview:'После добавления этого перехода',splitPreviewNote:'Расчётный вид после этого шага очереди, включая ранее выбранные переходы. Яркие линии — физические участки после разреза, цвет учитывает также альтернативные маршруты.',sideA:'Первая сторона',sideB:'Вторая сторона',bothRoutes:'Оба интервала',candidateOnRed:'На исходно красных участках',stopNoPositive:'Все подходящие варианты проверены: нет положительного следующего шага.',stopBudget:'Достигнут лимит плана.',stopAll:'Все кандидаты включены.',already_within_threshold:'Интервал уже соответствует порогу',negative_score:'Отрицательный балл',worsens_other_threshold:'Ухудшение другого норматива',no_positive_effect:'Нет положительного эффекта',plan_budget_reached:'Лимит плана'});
Object.assign(dict.tt,{corridors:'Кабатланмаган дәлил маршрутлар',corridorKm:'Иң озын ара',streets:'Кичүсез иң озын аралар',intervalListNote:'Озынлыгы буенча 15 кә кадәр аерым маршрут. Бер үк чылбыр кабатланмый.',splitPreview:'Бу кичүне өстәгәннән соң',splitPreviewNote:'Чиратның бу адымыннан соңгы исәп (алдагы кичүләр дә исәптә). Ачык сызыклар — бүленгән юллар; төстә башка маршрутлар да исәпләнә.',sideA:'Беренче як',sideB:'Икенче як',bothRoutes:'Ике ара',candidateOnRed:'Башта кызыл булган юлларда',stopNoPositive:'Барлык яраклы урыннар тикшерелде: уңай киләсе адым юк.',stopBudget:'План чикләренә җитте.',stopAll:'Барлык урыннар сайланды.',already_within_threshold:'Ара чиккә туры килә',negative_score:'Тискәре балл',worsens_other_threshold:'Башка чик начарая',no_positive_effect:'Уңай нәтиҗә юк',plan_budget_reached:'План чиге'});
Object.assign(dict.en,{corridors:'Unique interval witnesses',corridorKm:'Longest interval',streets:'Longest crossing-free intervals',intervalListNote:'Up to 15 distinct routes, sorted by length. Identical chains appear once.',splitPreview:'After adding this crossing',splitPreviewNote:'Counterfactual after this step, including earlier ranked crossings. Bright lines are the actual road pieces after splitting; their colours also account for alternative routes.',sideA:'First side',sideB:'Second side',bothRoutes:'Both intervals',candidateOnRed:'On initially red roads',stopNoPositive:'All eligible alternatives evaluated: no positive next step.',stopBudget:'Plan limit reached.',stopAll:'All candidates ranked.',already_within_threshold:'Interval already within threshold',negative_score:'Negative score',worsens_other_threshold:'Worsens another threshold',no_positive_effect:'No positive effect',plan_budget_reached:'Plan limit'});
Object.assign(dict.ru,{apartmentMode:'Учитывать число квартир в домах',aptUnit:'кв.-экв.',weightCoverage:'Привязано к сети квартир',unknownCounts:'Адресов без числа квартир',downloadWeights:'Скачать веса и связи домов (GeoJSON)',houseLinks:'Показывать связи домов с выбранным интервалом',attachedWeight:'Вес квартир на данном фрагменте',routeWeight:'Вес квартир на всём интервале',weightedMarginal:'Сокращение веса квартир в красной сети после предыдущих шагов',physicalGain:'Также сокращение красной длины',weightUnavailable:'Связи домов не загружены или не совпадают с расчётом.',weightMeaning:'Доля квартир, привязанных к исходно красным фрагментам; не наблюдаемый пешеходный поток.'});
Object.assign(dict.tt,{apartmentMode:'Йортлардагы фатир санын исәпкә алу',aptUnit:'фатир-экв.',weightCoverage:'Челтәргә бәйләнгән фатирлар',unknownCounts:'Фатир саны билгесез адреслар',downloadWeights:'Йортларның авырлыклары һәм бәйләнешләре (GeoJSON)',houseLinks:'Сайланган ара белән йортлар бәйләнешләрен күрсәтү',attachedWeight:'Бу кисемтәдәге фатир авырлыгы',routeWeight:'Бөтен арадагы фатир авырлыгы',weightedMarginal:'Алдагы адымнардан соң кызыл челтәрдәге фатир авырлыгы кимүе',physicalGain:'Кызыл озынлыкның да кимүе',weightUnavailable:'Йорт бәйләнешләре йөкләнмәгән яки исәпкә туры килми.',weightMeaning:'Башлангыч кызыл кисемтәләргә бәйләнгән фатирлар өлеше; күзәтелгән җәяүле агымы түгел.'});
Object.assign(dict.en,{apartmentMode:'Weight by apartments in buildings',aptUnit:'apt-eq',weightCoverage:'Apartments linked to the network',unknownCounts:'Addresses with unknown apartment counts',downloadWeights:'Download building weights and access links (GeoJSON)',houseLinks:'Show building links to the selected interval',attachedWeight:'Apartment weight on this fragment',routeWeight:'Apartment weight on the entire interval',weightedMarginal:'Reduction in apartment weight on red roads after preceding steps',physicalGain:'Also reduces red road length',weightUnavailable:'Building links are unavailable or do not match this calculation.',weightMeaning:'Share of linked apartments on initially red road fragments; not observed pedestrian flow.'});
function apartmentMode(){return $('apartment-mode').checked;}
function priorityUnit(){return t(apartmentMode()?'aptUnit':'m');}
function marginalLabel(){return t(apartmentMode()?'weightedMarginal':'marginal');}
function priorityFile(objective,weighted){return 'priorities'+(weighted?'-apartments':'')+(objective?'-'+objective:'')+'.geojson';}
function priorityModel(weighted){return weighted?'crossing-priorities-apartments-v1':'crossing-priorities-v8';}
Object.assign(dict.ru,{existingWeights:'Вес существующих переходов',showCrossingWeights:'Квартиро-эквиваленты на жёлтых кружках',walkRadius:'Длина пешего маршрута, м',crossingMetric:'Вес для окраски',reachableMetric:'Вся зона доступности',nearestMetric:'Только ближайший переход',noMappedApproach:'Нет привязки',crossingWeightNote:'Обводка — вес квартир, не соблюдение норм. Зоны перекрываются; ближайший переход учитывает каждый вход один раз.',crossingWeightMethod:'Методика веса существующих переходов',crossingWeightDownload:'Точки (GeoJSON)',crossingAuditDownload:'Связи с домами (CSV.GZ)',crossingWeightLoading:'Загружается квартирный вес переходов…',crossingWeightUnavailable:'Вес переходов не опубликован или не совпадает со снимком карты.',crossingWeightCovered:'Квартирный вес с доступом хотя бы к одному переходу',crossingWeightPoints:'Существующих точек',crossingWeightLinked:'С привязкой к пешей сети',crossingWeightHouses:'Домов',crossingWeightEntrances:'Входов / привязок домов',crossingWeightNoApproach:'Нет подтверждённой привязки к пешеходной сети; ноль не следует понимать как отсутствие спроса.',crossingWeightExisting:'Существующий переход',crossingWeightUnit:'кв.-экв.',crossingWeightRadius:'Пешее расстояние до',crossingWeightNoFlow:'Оценка доступности по OSM, не фактический пешеходный поток.'});
Object.assign(dict.tt,{existingWeights:'Булган кичүләрнең авырлыгы',showCrossingWeights:'Сары нокталарда фатир-эквивалентлар',walkRadius:'Җәяүле маршрут озынлыгы, м',crossingMetric:'Төс өчен авырлык',reachableMetric:'Бөтен барып җитү зонасы',nearestMetric:'Иң якын кичү генә',noMappedApproach:'Бәйләнеш юк',crossingWeightNote:'Кайма — фатирлар авырлыгы, нормативка туры килү түгел. Зоналар кисешә; иң якын кичү һәр керүне бер генә тапкыр саный.',crossingWeightMethod:'Булган кичүләр авырлыгын исәпләү',crossingWeightDownload:'Нокталар (GeoJSON)',crossingAuditDownload:'Йортлар белән бәйләнешләр (CSV.GZ)',crossingWeightLoading:'Кичүләрнең фатир авырлыгы йөкләнә…',crossingWeightUnavailable:'Кичүләр авырлыгы юк яки карта снимогына туры килми.',crossingWeightCovered:'Кимендә бер кичүгә барып җитә алган фатирлар авырлыгы',crossingWeightPoints:'Булган нокталар',crossingWeightLinked:'Җәяүле челтәренә бәйләнгән',crossingWeightHouses:'Йортлар',crossingWeightEntrances:'Керүләр / йорт бәйләнешләре',crossingWeightNoApproach:'Җәяүле челтәренә бәйләнеш табылмады; нуль ихтыяҗ булмауны аңлатмый.',crossingWeightExisting:'Булган кичү',crossingWeightUnit:'фатир-экв.',crossingWeightRadius:'Җәяүле арасы',crossingWeightNoFlow:'OSM буенча барып җитү бәясе, чын җәяүле агымы түгел.'});
Object.assign(dict.en,{existingWeights:'Existing crossing weights',showCrossingWeights:'Apartment-equivalents on yellow circles',walkRadius:'Walking-route distance, m',crossingMetric:'Colour by weight',reachableMetric:'Entire reachable catchment',nearestMetric:'Nearest crossing only',noMappedApproach:'No connection',crossingWeightNote:'The ring shows apartment weight, not compliance. Catchments overlap; nearest-crossing mode counts each entrance once.',crossingWeightMethod:'Existing crossing weight methodology',crossingWeightDownload:'Points (GeoJSON)',crossingAuditDownload:'Building access links (CSV.GZ)',crossingWeightLoading:'Loading existing crossing weights…',crossingWeightUnavailable:'Crossing weights are unavailable or do not match the map snapshot.',crossingWeightCovered:'Apartment weight with access to at least one crossing',crossingWeightPoints:'Existing points',crossingWeightLinked:'Connected to pedestrian network',crossingWeightHouses:'Buildings',crossingWeightEntrances:'Entrances / building connections',crossingWeightNoApproach:'No pedestrian-network connector found; zero does not mean no demand.',crossingWeightExisting:'Existing crossing',crossingWeightUnit:'apt-eq',crossingWeightRadius:'Walking distance up to',crossingWeightNoFlow:'OSM accessibility estimate, not observed pedestrian flow.'});
function methodUrl(page,candidate=null){const objective=$('priority-mode').value==='limit'?Number($('limit').value):0;const q=new URLSearchParams({lang,objective});if(apartmentMode())q.set('weight','apartments');if($('crossing-weights').checked){q.set('crossingweights','1');q.set('radius',$('crossing-catchment-radius').value);q.set('catchment',$('crossing-catchment-metric').value);}if(candidate!==null){q.set('candidate',candidate);q.set('model',priorityModel(apartmentMode()));if(priorityData){q.set('snapshot',priorityData.osmTimestamp);q.set('baseModel',priorityData.baseModel);}}return 'method-'+page+'.html?'+q.toString()+(candidate===null?'':'#audit');}
function updateMethods(){for(const [id,page] of [['method-graph','graph'],['method-metrics','metrics'],['method-priorities','priorities'],['method-priority-general','priorities']])$(id).href=methodUrl(page);$('method-existing-crossings').href=methodUrl('metrics')+'#existing-crossings';}
$('apartment-mode').checked=params.get('weight')==='apartments';
$('crossing-weights').checked=params.get('crossingweights')==='1';
if([200,400,500,800].includes(Number(params.get('radius'))))$('crossing-catchment-radius').value=params.get('radius');
if(params.get('catchment')==='nearest')$('crossing-catchment-metric').value='nearest';
let lang=['tt','ru','en'].includes(params.get('lang'))?params.get('lang'):'tt',data=null;const t=k=>dict[lang][k]||k;
const map=L.map('map',{zoomControl:false,preferCanvas:true,minZoom:9,maxZoom:19}).fitBounds([[55.5569494,48.7235616],[55.9538704,49.4521040]]);
map.attributionControl.setPrefix('<a href="https://leafletjs.com">Leaflet</a>');
L.control.zoom({position:'topright'}).addTo(map);
const base=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'}).addTo(map);
const group=L.layerGroup().addTo(map);
const selectionPane=map.createPane('selectionPane');selectionPane.style.zIndex='550';selectionPane.style.pointerEvents='none';
const selectionRenderer=L.canvas({pane:'selectionPane'});
const highlighted=L.layerGroup().addTo(map);
const houseLayer=L.layerGroup().addTo(map);
let houseData=null,houseByEdge=new Map(),houseRequest=0,houseFailed=false;
const crossingPane=map.createPane('crossingPane');crossingPane.style.zIndex='560';crossingPane.style.pointerEvents='none';
const crossingRenderer=L.canvas({pane:'crossingPane'});
const crossingsLayer=L.layerGroup();
const selectedCrossings=L.layerGroup().addTo(map);
const crossingWeightPane=map.createPane('crossingWeightPane');crossingWeightPane.style.zIndex='565';crossingWeightPane.style.pointerEvents='none';
const crossingWeightRenderer=L.svg({pane:'crossingWeightPane'}),crossingWeightLayer=L.layerGroup();
let crossingWeightData=null,crossingWeightFailed=false,crossingWeightLoading=false;
// A canvas in a higher pane captures clicks even on transparent pixels.
// Use SVG for the small point layer: only its actual interactive paths receive
// pointer events; clicks elsewhere reach the road canvas underneath.
const proposalPane=map.createPane('proposalPane');proposalPane.style.zIndex='570';proposalPane.style.pointerEvents='none';
const proposalRenderer=L.svg({pane:'proposalPane'}),proposalLayer=L.layerGroup();
let priorityData=null,priorityFailed=false,priorityMarkers=new Map(),priorityRequest=0;
let featureById=new Map(),routeById=new Map(),crossingPoints=new Map(),selectedRoute=null,crossingRadius=0;
const crossingKinds=new Set(['node','snap','marked_way','grade_candidate']);
map.on('popupclose',clearSelection);
map.on('zoomend',updateCrossingMarkers);map.on('zoomend',renderCrossingWeights);
function num(x,d=0){return Number(x).toLocaleString(lang==='tt'?'ru':lang,{maximumFractionDigits:d});}
function nm(p){return lang==='tt'&&p.tt?p.tt:p.name||t('unnamed')+' · '+p.class;}
function setlang(){document.documentElement.lang=lang;document.title=t('brand')+' · '+t('title');$('brand').textContent=t('brand');$('lang').value=lang;document.querySelectorAll('[data-t]').forEach(e=>e.textContent=t(e.dataset.t));const prev=$('limit').value||'400';$('limit').replaceChildren(...norms.map(n=>new Option(n.m+' '+t('m')+' — '+n.ref,n.m)));$('limit').value=prev;updateNorm();updateMethods();render();}
function routeLength(p){return p.routeLength;}
const sp='https://meganorm.ru/mega_doc/norm_update_26042025/normy/0/sp_396_1325800_2018_svod_pravil_ulitsy_i_dorogi_naselennykh.html';
const gost='https://rags.ru/documents/prod/prikaz/29/izmen_28416.html';
const norms=[
 {m:150,ref:'СП 396.1325800.2018, 7.3.3',url:sp,ru:'Нижняя граница 150–250 м для местных улиц в жилой и общественной застройке.',tt:'Торак һәм җәмәгать төзелеше зонасындагы җирле урамнар: 150–250 м арасының түбән чиге.',en:'Lower end of the 150–250 m interval for local streets in residential and public development.'},
 {m:200,ref:'ГОСТ Р 52766-2007, 4.5.2.1 (изм. № 3)',url:gost,ru:'Нижняя граница 200–500 м для участков дорог, проходящих через населённые пункты, кроме переходов у перекрёстков; более строгий сценарий.',tt:'Торак пункт аша узучы юллар өчен 200–500 м арасының түбән чиге (юл чатындагы кичүләрдән тыш); кырысрак сценарий.',en:'Lower end of the 200–500 m range for roads passing through settlements, excluding crossings at intersections; stricter scenario.'},
 {m:250,ref:'СП 396.1325800.2018, 7.3.3',url:sp,ru:'Верхняя граница 150–250 м для местных улиц в жилой и общественной застройке.',tt:'Торак һәм җәмәгать төзелеше зонасындагы җирле урамнар: 150–250 м арасының югары чиге.',en:'Upper end of the 150–250 m interval for local streets in residential and public development.'},
 {m:300,ref:'СП 396.1325800.2018, 7.3.3 / 7.3.13',url:sp,ru:'Нижняя граница 300–400 м для указанных категорий городских и районных магистралей и соответствующих внеуличных переходов; более строгий сценарий.',tt:'Күрсәтелгән шәһәр һәм район магистральләре һәм төрле биеклектәге кичүләр өчен 300–400 м арасының түбән чиге.',en:'Lower end of the 300–400 m range for the specified urban/district arterials and relevant grade-separated crossings; stricter scenario.'},
 {m:400,ref:'СП 396.1325800.2018, 7.3.3 / 7.3.13',url:sp,ru:'Верхняя граница 300–400 м для городских и районных магистралей указанных в п. 7.3.3 категорий; для внеуличных переходов на магистралях — п. 7.3.13.',tt:'7.3.3 пунктында күрсәтелгән шәһәр һәм район магистральләре өчен 300–400 м арасының югары чиге; төрле биеклектәге кичүләр — 7.3.13.',en:'Upper end of the 300–400 m range for the urban and district arterial categories in 7.3.3; grade-separated crossings on arterials: 7.3.13.'},
 {m:500,ref:'ГОСТ Р 52766-2007, 4.5.2.1 (изм. № 3)',url:gost,ru:'Верхняя граница 200–500 м для участков дорог, проходящих через населённые пункты, кроме переходов у перекрёстков. Для улиц ГОСТ отсылает к СП.',tt:'Торак пункт аша узучы юллар өчен 200–500 м арасының югары чиге (юл чатындагы кичүләрдән тыш). Урамнар өчен ГОСТ СП таләпләренә сылтый.',en:'Upper end of the 200–500 m range for road sections passing through settlements, excluding crossings at intersections. For streets, GOST refers to the SP standards.'}
];
function updateNorm(){const n=norms.find(n=>n.m===Number($('limit').value))||norms[4];$('norm-ref').href=n.url;$('norm-ref').textContent=n.ref;$('norm-note').textContent=n[lang];}
function color(p,L,selected=false){return routeLength(p)>L?(selected?'#ff1736':'#861524'):(selected?'#20d463':'#16824a');}
// A cut is a crossing terminal, not an ordinary OSM way endpoint.
function collectCrossingPoints(features){
 const points=new Map();
 for(const f of features){
  const p=f.properties,c=f.geometry.coordinates;
  for(const [kind,coord] of [[p.fromKind,c[0]],[p.toKind,c[c.length-1]]]){
   if(!crossingKinds.has(kind))continue;
   const key=coord.join(','),old=points.get(key);
   // Prefer mapped crossings over a coincident potential grade-separated crossing.
   if(!old||old.kind==='grade_candidate'&&kind!=='grade_candidate')points.set(key,{coord,kind});
  }
 }
 return points;
}
function crossingMarker(point,radius){
 const candidate=point.kind==='grade_candidate';
 return L.circleMarker([point.coord[1],point.coord[0]],{pane:'crossingPane',renderer:crossingRenderer,interactive:false,radius,
  color:candidate?'#d8a700':'#604800',weight:candidate?2:1,opacity:1,fillColor:'#ffdc00',fillOpacity:candidate?0:1});
}
function updateCrossingMarkers(){
 if(!$('crossings').checked||map.getZoom()<12){if(map.hasLayer(crossingsLayer))map.removeLayer(crossingsLayer);return;}
 const radius=map.getZoom()<14?2.5:map.getZoom()<16?3.5:4.5;
 if(!crossingRadius){for(const point of crossingPoints.values())crossingsLayer.addLayer(crossingMarker(point,radius));}
 else if(radius!==crossingRadius)crossingsLayer.eachLayer(layer=>layer.setRadius(radius));
 crossingRadius=crossingPoints.size?radius:0;
 if(!map.hasLayer(crossingsLayer))map.addLayer(crossingsLayer);
}
function crossingWeightColor(weight,approaches){
 if(!approaches)return '#777f88';
 return weight<100?'#7697ba':weight<500?'#359b9a':weight<1000?'#e9a426':weight<2500?'#ed6631':'#c5256b';
}
function crossingWeightIndex(){return crossingWeightData?.radii.indexOf(Number($('crossing-catchment-radius').value))??-1;}
function crossingWeightValue(p,i,metric){return (metric==='nearest'?p.nearestWeight:p.reachableWeight)[i];}
function validCrossingWeights(){return crossingWeightData&&data&&crossingWeightData.osmTimestamp===data.osmTimestamp&&crossingWeightData.baseModel===data.model;}
function crossingWeightPopup(p,i){
 const div=document.createElement('div'),title=document.createElement('b');title.textContent=t('crossingWeightExisting')+' · #'+p.id;div.append(title);
 const row=(label,value)=>{const el=document.createElement('div');el.textContent=label+': '+value;div.append(el);};
 const unit=t('crossingWeightUnit');
 row(t('crossingWeightRadius'),crossingWeightData.radii[i]+' '+t('m'));
 row(t('reachableMetric'),num(p.reachableWeight[i],1)+' '+unit);
 row(t('nearestMetric'),num(p.nearestWeight[i],1)+' '+unit);
 row(t('crossingWeightHouses'),num(p.reachableBuildings[i])+' / '+t('nearestMetric')+': '+num(p.nearestBuildings[i]));
 row(t('crossingWeightEntrances'),num(p.reachableEntrances[i]));
 if(!p.approaches){const el=document.createElement('p');el.textContent=t('crossingWeightNoApproach');div.append(el);}
 const note=document.createElement('p');note.textContent=t('crossingWeightNoFlow');div.append(note);
 for(const [kind,ids] of [['node',p.nodeIds],['way',p.wayIds]])for(const id of ids){
  const a=document.createElement('a');a.href='https://www.openstreetmap.org/'+kind+'/'+id;a.target='_blank';a.rel='noopener';a.textContent='OSM '+id;div.append(a,document.createElement('br'));
 }
 const a=document.createElement('a');a.href=methodUrl('metrics')+'#existing-crossings';a.textContent=t('crossingWeightMethod');div.append(a);
 return div;
}
function renderCrossingWeights(){
 const show=$('crossing-weights').checked,box=$('crossing-weight-controls'),summary=$('crossing-weight-summary');
 box.hidden=!show;
 crossingWeightLayer.clearLayers();if(map.hasLayer(crossingWeightLayer))map.removeLayer(crossingWeightLayer);
 if(!show)return;
 if(!validCrossingWeights()){summary.textContent=t(crossingWeightFailed||crossingWeightData&&data?'crossingWeightUnavailable':'crossingWeightLoading');return;}
 const idx=crossingWeightIndex();if(idx<0)return;
 const metric=$('crossing-catchment-metric').value,zoom=map.getZoom(),radius=zoom<13?3.5:zoom<15?4.5:6;
 const d=crossingWeightData;
 summary.textContent=t('crossingWeightPoints')+': '+num(d.features.length)+' · '+t('crossingWeightLinked')+': '+num(d.crossingsWithApproaches)+'. '+t('crossingWeightCovered')+': '+num(d.coveredWeight[idx],1)+' / '+num(d.knownFlats)+' '+t('crossingWeightUnit')+' ('+num(100*d.coveredWeight[idx]/d.knownFlats,1)+'%).';
 for(const f of d.features){
  const p=f.properties,v=crossingWeightValue(p,idx,metric),[lon,lat]=f.geometry.coordinates;
  const marker=L.circleMarker([lat,lon],{pane:'crossingWeightPane',renderer:crossingWeightRenderer,radius,color:crossingWeightColor(v,p.approaches),weight:zoom<13?2.4:3.5,fillColor:'#ffdc00',fillOpacity:1,opacity:1});
  marker.bindTooltip(p.approaches?num(v,1)+' '+t('crossingWeightUnit'):t('noMappedApproach'));
  marker.bindPopup(()=>crossingWeightPopup(p,idx),{autoPan:false,maxWidth:315});marker.on('popupopen',clearSelection);
  crossingWeightLayer.addLayer(marker);
 }
 crossingWeightLayer.addTo(map);
}
function loadCrossingWeights(){
 if(!$('crossing-weights').checked||crossingWeightLoading||crossingWeightData){renderCrossingWeights();return;}
 crossingWeightLoading=true;crossingWeightFailed=false;renderCrossingWeights();
 fetch('crossing-apartments.geojson',{cache:'no-cache'}).then(r=>{if(!r.ok)throw Error(r.status);return r.json()}).then(d=>{
  if(d.model!=='existing-crossing-apartments-v1'||JSON.stringify(d.radii)!=='[200,400,500,800]'||!d.features?.length||!(d.knownFlats>0))throw Error('Invalid existing crossing weights');
  crossingWeightData=d;
 }).catch(e=>{crossingWeightFailed=true;console.warn(e);}).finally(()=>{crossingWeightLoading=false;renderCrossingWeights()});
}
function crossingWeightSettings(){
 const q=new URLSearchParams(location.search);
 if($('crossing-weights').checked){q.set('crossingweights','1');q.set('radius',$('crossing-catchment-radius').value);q.set('catchment',$('crossing-catchment-metric').value);}
 else{q.delete('crossingweights');q.delete('radius');q.delete('catchment');}
 history.replaceState(null,'','?'+q);updateMethods();map.closePopup();loadCrossingWeights();
}
function updateSelectedCrossings(){
 selectedCrossings.clearLayers();
 if(!selectedRoute||!$('crossings').checked)return;
 // In a crossing-stopped route, a crossing endpoint can only occur at its
 // beginning or end; never mark internal junctions or map boundaries.
 const features=selectedRoute.edgeIds.map(id=>featureById.get(id)).filter(Boolean);
 for(const point of collectCrossingPoints(features).values())selectedCrossings.addLayer(crossingMarker(point,6));
}
function clearSelection(){houseLayer.clearLayers();highlighted.clearLayers();selectedCrossings.clearLayers();selectedRoute=null;}
function showRoute(p){
 clearSelection();
 const r=routeById.get(p.routeId);if(!r)return;
 selectedRoute=r;
 const limit=Number($('limit').value),selectedColor=color(p,limit,true);
 // Use the ordered, complete route underlying the length in the popup.
 // The clicked feature is painted last and slightly thicker.
 for(const id of [...r.edgeIds.filter(id=>id!==p.id),p.id]){
  const f=featureById.get(id);
  if(f)highlighted.addLayer(L.geoJSON(f,{interactive:false,pane:'selectionPane',renderer:selectionRenderer,style:{color:selectedColor,weight:id===p.id?11:7,opacity:1}}));
 }
 updateSelectedCrossings();drawHouseLinks();
}
function validHouseData(){return apartmentMode()&&houseData&&data&&priorityData&&houseData.osmTimestamp===data.osmTimestamp&&houseData.baseModel===data.model&&houseData.weightSourceBlob===priorityData.weightSourceBlob&&Math.abs(houseData.weightTotal-priorityData.weightTotal)<.01;}
function drawHouseLinks(){
 houseLayer.clearLayers();
 if(!selectedRoute||!$('house-links').checked||!validHouseData())return;
 for(const id of selectedRoute.edgeIds)for(const entry of houseByEdge.get(id)||[]){
  const a=entry.access;
  houseLayer.addLayer(L.polyline(a.coordinates.map(c=>[c[1],c[0]]),{pane:'selectionPane',renderer:selectionRenderer,interactive:false,color:'#1976d2',weight:2,opacity:.85,dashArray:'4 4'}));
  const c=entry.house.geometry.coordinates;
  houseLayer.addLayer(L.circleMarker([c[1],c[0]],{pane:'selectionPane',renderer:selectionRenderer,interactive:false,radius:4,color:'#115ca2',fillColor:'#8ed6ff',fillOpacity:.9,weight:1}));
 }
}
function loadHouseData(){
 const token=++houseRequest;houseData=null;houseByEdge.clear();houseFailed=false;houseLayer.clearLayers();
 if(!apartmentMode())return;
 fetch('apartment-weights.geojson',{cache:'no-cache'}).then(r=>{if(!r.ok)throw Error(r.status);return r.json()}).then(d=>{
  if(token!==houseRequest)return;
  if(d.model!=='apartment-access-v1'||!d.features||!d.edgeWeights)throw Error('Invalid apartment access weights');
  houseData=d;for(const house of d.features)for(const access of house.properties.accesses){if(!houseByEdge.has(access.edgeId))houseByEdge.set(access.edgeId,[]);houseByEdge.get(access.edgeId).push({house,access});}
  renderPriorities();drawHouseLinks();
 }).catch(e=>{if(token!==houseRequest)return;houseFailed=true;console.warn(e);renderPriorities()});
}
function popup(p,L){
 const el=document.createElement('div'),h=document.createElement('b');h.textContent=nm(p);el.append(h);const len=routeLength(p);
 for(const [k,v] of [[routeLength(p)>L?'result':'within',num(L)+' '+t('m')],['roadClass',p.class],['routeLength',num(len)+' '+t('m')],['edgeLength',num(p.length)+' '+t('m')],['excess',num(Math.max(0,len-L))+' '+t('m')],['missing',num(Math.max(0,Math.ceil(len/L)-1))],['side',num(p.sidewalk)+'%'],['begin',t(p.begin)],['end',t(p.end)]]){
  const row=document.createElement('div');row.textContent=t(k)+': '+v;el.append(row);
 }
 if(p.residentialEvidence?.length){const row=document.createElement('div');row.textContent=t('residentialBasis')+': '+p.residentialEvidence.map(t).join(' · ');el.append(row);}
 if(p.longitudinalSidewalk){const sw=p.longitudinalSidewalk;for(const [k,v] of [['supportLength',num(sw.supportedMetres,1)+' / '+num(sw.sourceWayLength,1)+' '+t('m')],['taggedLength',num(sw.taggedMetres,1)+' '+t('m')],['continuousLength',num(sw.longest,1)+' '+t('m')]]){
  const row=document.createElement('div');row.textContent=t(k)+': '+v;el.append(row);
 }if(sw.crossingCorroboration){const row=document.createElement('div');row.textContent=t('crossingCorroboration');el.append(row);}
 for(const id of sw.ways){const row=document.createElement('div'),a=document.createElement('a');a.href='https://www.openstreetmap.org/way/'+id;a.target='_blank';a.rel='noopener';a.textContent=t('sidewalkWay')+' · OSM '+id;row.append(a);el.append(row);}}
 const r=routeById.get(p.routeId);
 if(validHouseData()){for(const [k,v] of [['attachedWeight',houseData.edgeWeights[p.id]||0],['routeWeight',(r?.edgeIds||[p.id]).reduce((a,id)=>a+(houseData.edgeWeights[id]||0),0)]]){const row=document.createElement('div');row.textContent=t(k)+': '+num(v,1)+' '+priorityUnit();el.append(row);}}
 if(r){const row=document.createElement('div');row.textContent=t('routeFragments')+': '+num(r.edgeIds.length);el.append(row);}
 if(p.component){const row=document.createElement('div');row.textContent=({tt:'Граф өлеше',ru:'Компонент графа',en:'Graph component'}[lang])+': '+p.component+' · #'+p.routeId;el.append(row);}
 if(r&&r.sameCrossing){const note=document.createElement('p');note.textContent={tt:'Юл шул ук кичүгә кайта.',ru:'Цепочка возвращается к тому же переходу.',en:'The route returns to the same crossing.'}[lang];el.append(note);}
 if(r){for(const [kind,id,label] of [[r.begin,r.beginOsmId,'begin'],[r.end,r.endOsmId,'end']]){if(!id)continue;const div=document.createElement('div'),a=document.createElement('a');a.href='https://www.openstreetmap.org/'+(['node','snap'].includes(kind)?'node/':'way/')+id;a.target='_blank';a.rel='noopener';a.textContent=t(label)+' · OSM '+id;div.append(a);el.append(div);}}
 if(r){const names=new Map();for(const id of r.edgeIds){const f=featureById.get(id)?.properties;if(!f)continue;const key=f.name||'class:'+f.class;if(!names.has(key)||(lang==='tt'&&f.tt))names.set(key,nm(f));}const row=document.createElement('p');row.textContent=t('routeNames')+': '+[...names.values()].join(' → ');el.append(row);}
 if(p.edge||p.gradeOnly||p.searchLimited){const note=document.createElement('p');note.textContent=[p.edge?t('partial'):'',p.gradeOnly?t('gradeOnly'):'',p.searchLimited?t('limited'):''].filter(Boolean).join(' · ');el.append(note);}
 if(p.ways?.length){const a=document.createElement('a');a.href='https://www.openstreetmap.org/way/'+p.ways[0];a.target='_blank';a.rel='noopener';a.textContent='OSM '+p.ways[0];el.append(a);}return el;
}
function canonicalRouteKey(r){
 const forward=r.edgeIds.join(','),reverse=[...r.edgeIds].reverse().join(',');
 return forward<reverse?forward:reverse;
}
function longestIntervals(routes,limit,count=15){
 const seen=new Set(),result=[];
 for(const r of [...routes].sort((a,b)=>b.length-a.length||a.id-b.id)){
  if(r.length<=limit||!r.edgeIds.length)continue;
  const key=canonicalRouteKey(r);if(seen.has(key))continue;
  seen.add(key);result.push(r);if(result.length>=count)break;
 }
 return result;
}
function fitSelection(bounds,maxZoom=17){
 if(bounds.isValid())map.fitBounds(bounds,{paddingTopLeft:[Math.min(355,map.getSize().x*.45),35],paddingBottomRight:[35,35],maxZoom});
}
function renderIntervals(limit){
 const list=$('streets');list.replaceChildren();
 const representatives=new Map();
 for(const f of data.features){const p=f.properties;if(!representatives.has(p.routeId))representatives.set(p.routeId,p);}
 for(const r of longestIntervals(data.routes,limit)){
  const p=representatives.get(r.id);if(!p)continue;
  const names=[],bounds=LBounds();
  for(const id of r.edgeIds){
   const f=featureById.get(id);if(!f)continue;
   const name=nm(f.properties);if(names.at(-1)!==name)names.push(name);
   for(const c of f.geometry.coordinates)bounds.extend([c[1],c[0]]);
  }
  const li=document.createElement('li'),button=document.createElement('button'),description=document.createElement('span'),name=document.createElement('span'),detail=document.createElement('small'),length=document.createElement('strong');
  name.textContent=names.length<=2?names.join(' → '):names[0]+' → … → '+names.at(-1);
  detail.textContent='#'+r.id+' · '+r.edgeIds.length+' '+t('routeFragments')+' · '+t(r.begin)+' → '+t(r.end);
  description.append(name,detail);length.textContent=num(r.length,1)+' '+t('m');button.append(description,length);
  button.onclick=()=>{
   map.closePopup();fitSelection(bounds);
   const f=featureById.get(p.id),coords=f.geometry.coordinates,mid=coords[Math.floor(coords.length/2)];
   map.openPopup(popup(p,limit),[mid[1],mid[0]],{autoPan:false});
   showRoute(p);
  };
  li.append(button);list.append(li);
 }
}
function render(){
 if(!data){$('warning').textContent=failed?t('unavailable'):t('loading');return;}
 const limit=Number($('limit').value);updateNorm();group.clearLayers();clearSelection();
 const visible=data.features;
 const above=data.features.filter(f=>routeLength(f.properties)>limit);let axes=0,routes=new Set(),max=0;
 for(const f of above){const p=f.properties;axes+=p.length;routes.add(routeById.has(p.routeId)?canonicalRouteKey(routeById.get(p.routeId)):String(p.routeId));max=Math.max(max,routeLength(p));}
 const collection={type:'FeatureCollection',features:visible};
 window.L.geoJSON(collection,{style:f=>{const p=f.properties;return {color:color(p,limit),weight:4,opacity:.94};},onEachFeature:(f,layer)=>{const p=f.properties,tip=document.createElement('span');tip.textContent=nm(p)+' · '+num(routeLength(p))+' '+t('m');layer.bindTooltip(tip);layer.bindPopup(()=>popup(p,limit));layer.on('popupopen',()=>showRoute(p));}}).addTo(group);
 $('count').textContent=num(above.length);$('km').textContent=num(axes/1000,1)+' '+t('km');$('corridors').textContent=num(routes.size);$('corridorKm').textContent=num(max/1000,1)+' '+t('km');
 $('network').textContent=t('network')+': '+num(data.networkLength/1000,1)+' '+t('km')+' · '+t('within')+': '+num(data.features.filter(f=>routeLength(f.properties)<=limit).length);
 $('stamp').textContent=t('source')+': '+data.osmTimestamp.replace('T',' ').replace('Z',' UTC');$('warning').textContent=data.features.some(f=>f.properties.searchLimited)?t('limited'):'';if(Date.now()-Date.parse(data.osmTimestamp)>7*864e5)$('warning').textContent=t('source')+' '+data.osmTimestamp.slice(0,10)+' — '+t('unavailable');
 renderPriorities();
 renderIntervals(limit);renderCrossingWeights();
}
function previewSegments(p,idx){
 const segments=new Map();
 for(const side of p.splitRoutes||[])for(const edge of side.segments||[]){
  const old=segments.get(edge.simulationEdgeId);
  segments.set(edge.simulationEdgeId,{...edge,red:edge.redAt[idx],adjacent:edge.adjacent||old?.adjacent||false});
 }
 return [...segments.values()];
}
function showPrioritySplit(p){
 clearSelection();
 const idx=priorityData.limits.indexOf(Number($('limit').value));
 if(idx<0||!p.splitRoutes?.length)return;
 const lines=previewSegments(p,idx).map(edge=>({edge,latlngs:edge.coordinates.map(c=>[c[1],c[0]])}));
 const bounds=LBounds(),style={interactive:false,pane:'selectionPane',renderer:selectionRenderer,opacity:1};
 for(const {edge,latlngs} of lines){
  for(const pt of latlngs)bounds.extend(pt);
  highlighted.addLayer(L.polyline(latlngs,{...style,color:'#fff',weight:edge.adjacent?13:10}));
 }
 for(const {edge,latlngs} of lines){
  highlighted.addLayer(L.polyline(latlngs,{...style,color:edge.red?'#ff1736':'#20d463',weight:edge.adjacent?10:7}));
 }
 fitSelection(bounds);
}
function priorityPopup(p){
 const el=document.createElement('div'),head=document.createElement('b');head.textContent=(p.rank?'#'+p.rank+' · ':'')+nm(p);el.append(head);
 for(const row of [[t('evidence'),t(p.evidence)],[t('priorityRank'),p.rank||t('unranked')]]){
  const x=document.createElement('div');x.textContent=row.join(': ');el.append(x);
 }
 const evidence=document.createElement('p');evidence.textContent=t('siteUnsurveyed');el.append(evidence);
 const meta=(label,value)=>{const x=document.createElement('div');x.textContent=label+': '+value;el.append(x);};
 if(p.approachMetres?.length)meta(t('geometryDistances'),p.approachMetres.map(v=>num(v,1)+' '+t('m')).join(' / '));
 if(p.approachAngles?.length)meta(t('geometryAngles'),p.approachAngles.map(v=>num(v,1)+'°').join(' / '));
 function osmNode(id,label){const x=document.createElement('div'),a=document.createElement('a');a.href='https://www.openstreetmap.org/node/'+id;a.target='_blank';a.rel='noopener';a.textContent=label+' · OSM '+id;x.append(a);el.append(x);}
 if(p.approachKinds?.length)meta(t('approachKind'),p.approachKinds.map(t).join(' / '));
 for(const id of p.approachNodes||[])osmNode(id,t('terminalNodes'));
 if(p.junction){osmNode(p.junction.node,t('streetJunction'));meta(t('junctionDistance'),num(p.junction.distance,1)+' '+t('m')+' · '+p.junction.highway);}
 if(p.rank){
  const i=priorityData.limits.indexOf(Number($('limit').value)),meters=v=>num(v,1)+' '+t('m');
  meta(t('beforeSplit'),meters(p.beforeRouteLength));
  meta(t('splitLengths'),p.splitLengths.map(meters).join(' / '));
  if(i>=0&&p.splitRoutes?.length===2){
   const preview=document.createElement('div');preview.className='split-preview';
   const title=document.createElement('b');title.textContent=t('splitPreview');preview.append(title);
   p.splitRoutes.forEach((side,j)=>{
    const row=document.createElement('div');row.className=side.redAt[i]?'split-side bad-side':'split-side ok-side';
    row.textContent=t(j===0?'sideA':'sideB')+': '+meters(side.length)+' — '+t(side.redAt[i]?'result':'within');preview.append(row);
   });
   const note=document.createElement('p');note.textContent=t('splitPreviewNote');preview.append(note);el.append(preview);
  }

  meta(t('pressureLengths'),p.pressureLengths.map(meters).join(' / '));
  if(i>=0){const unit=v=>num(v,1)+' '+priorityUnit();meta(t('balancePenalty'),unit(p.splitPenalty[i]));meta(t('adjustedGain'),unit(p.adjustedGain[i]));if(p.physicalRedReduction)meta(t('physicalGain'),meters(p.physicalRedReduction[i]));}
  const title=document.createElement('p');title.textContent=marginalLabel();el.append(title);
  priorityData.limits.forEach((limit,i)=>{const x=document.createElement('div');x.textContent=limit+' '+t('m')+': '+num(p.redReduction[i],1)+' '+priorityUnit();el.append(x);});
 }
 for(const [id,label] of [[p.way,t('roadClass')],...[...new Set(p.approachWays)].map(id=>[id,t('approach')])]){
  const x=document.createElement('div'),a=document.createElement('a');a.href='https://www.openstreetmap.org/way/'+id;a.target='_blank';a.rel='noopener';a.textContent=label+' · '+id;x.append(a);el.append(x);
 }
 const audit=nodeAudit(p);el.append(audit);
 return el;
}
function nodeAudit(p){const row=document.createElement('p'),a=document.createElement('a');a.href=methodUrl('priorities',p.id);a.textContent=t('auditPriority');row.append(a);return row;}
// A joint ranking is not evidence of a violation at the map's current
// threshold. Never place recommendation markers on initially green roads.
function visiblePriority(f,limit,idx){
 const p=f.properties,road=featureById.get(p.edgeId);
 return p.rank>0&&road&&routeLength(road.properties)>limit&&
  (p.adjustedGain?.[idx]??-1)>=-.001&&((p.redReduction?.[idx]||0)>.001||(p.deficitReduction?.[idx]||0)>.001);
}
function renderPriorities(){
 const tbody=$('city-metrics').querySelector('tbody');tbody.replaceChildren();
 const budget=$('proposal-budget'),list=$('priorities');list.replaceChildren();proposalLayer.clearLayers();priorityMarkers.clear();
 const valid=priorityData&&data&&priorityData.osmTimestamp===data.osmTimestamp&&priorityData.baseModel===data.model&&Math.abs(priorityData.networkLength-data.networkLength)<2;
 budget.disabled=!valid;
 $('weight-coverage').hidden=!apartmentMode();$('weight-download').hidden=!apartmentMode();$('house-link-toggle').hidden=!apartmentMode();
 $('weight-coverage').textContent=apartmentMode()&&valid?t('weightCoverage')+': '+num(priorityData.weightTotal,1)+' / '+num(priorityData.knownFlats)+' · '+num(100*priorityData.weightTotal/priorityData.knownFlats,2)+'%. '+t('unknownCounts')+': '+num(priorityData.unknownFlatsRecords)+'. '+t('weightMeaning')+(houseFailed?' '+t('weightUnavailable'):''):'';
 if(!data)return;
 const weighted=apartmentMode(),network=weighted&&valid?priorityData.weightTotal:data.networkLength,limit=Number($('limit').value),pct=n=>num(100*n/network,2)+'%';
 const base=norms.map(n=>data.features.reduce((a,f)=>a+(routeLength(f.properties)>n.m?f.properties.length:0),0));
 if(!valid){
  $('proposal-status').textContent=priorityFailed||priorityData?t('priorityUnavailable'):t('priorityLoading');
  $('deficit-score').textContent='';
  norms.forEach((n,i)=>{const tr=document.createElement('tr');if(n.m===limit)tr.className='active';for(const val of [n.m+' '+t('m'),weighted?'—':pct(base[i]),'—','—']){const td=document.createElement('td');td.textContent=val;tr.append(td)}tbody.append(tr);});
  if(map.hasLayer(proposalLayer))map.removeLayer(proposalLayer);return;
 }
 const ranked=priorityData.features.filter(f=>f.properties.rank>0).sort((a,b)=>a.properties.rank-b.properties.rank);
 const max=ranked.length,selected=budget.dataset.initialized?Math.min(max,Number(budget.value)):Math.min(max,30);
 const counts=[...new Set([0,5,10,20,30,50,100,150,200,max,selected].filter(n=>n<=max))].sort((a,b)=>a-b);
 budget.replaceChildren(...counts.map(n=>new Option(n===max?n+' · '+t('proposalBudgetAll'):String(n),n)));budget.value=String(selected);budget.dataset.initialized='1';
 const included=ranked.slice(0,selected),after=included.length?included.at(-1).properties.cityRedAfter:priorityData.baselineRed;

 priorityData.limits.forEach((n,i)=>{const tr=document.createElement('tr');if(n===limit)tr.className='active';for(const val of [n+' '+t('m'),pct(priorityData.baselineRed[i]),pct(after[i]),weighted?num(priorityData.baselineRed[i]-after[i],1)+' '+priorityUnit():num((priorityData.baselineRed[i]-after[i])/1000,2)+' '+t('km')]){const td=document.createElement('td');td.textContent=val;tr.append(td)}tbody.append(tr);});
 const idx=priorityData.limits.indexOf(limit),defAfter=priorityData.baselineDeficit[idx]-included.reduce((a,f)=>a+f.properties.deficitReduction[idx],0);
 const visible=ranked.filter(f=>visiblePriority(f,limit,idx)),visiblePlan=included.filter(f=>visiblePriority(f,limit,idx));
 const redCandidates=priorityData.features.filter(f=>routeLength(featureById.get(f.properties.edgeId)?.properties||{routeLength:0})>limit).length;
 const statuses={no_positive_candidate:'stopNoPositive',plan_budget_reached:'stopBudget',all_candidates_ranked:'stopAll'};
 $('proposal-status').textContent=t('candidates')+': '+num(priorityData.features.length)+' · '+t('candidateOnRed')+': '+num(redCandidates)+' · '+t('ranked')+': '+num(max)+' · '+t('visiblePriorities')+': '+num(visible.length)+'. '+(statuses[priorityData.stopReason]?t(statuses[priorityData.stopReason])+' ':'')+($('priority-mode').value==='all'?t('globalPlanNote'):'');

 $('deficit-score').textContent=t('deficitIndex')+': '+pct(priorityData.baselineDeficit[idx])+' → '+pct(defAfter);
 for(const f of visible){
  const p=f.properties,[lon,lat]=f.geometry.coordinates,active=p.rank>0&&p.rank<=selected;
  const marker=L.circleMarker([lat,lon],{pane:'proposalPane',renderer:proposalRenderer,radius:active?6:4,color:'#1767bd',weight:active?2:1.5,fillColor:'#0079df',fillOpacity:active?.95:0,opacity:active?1:.75});
  marker.bindTooltip(String(p.rank),{permanent:true,direction:'right',offset:[8,0],className:'priority-rank',opacity:1,interactive:false});
  marker.bindPopup(()=>priorityPopup(p),{autoPan:false,maxWidth:315});marker.on('popupopen',()=>showPrioritySplit(p));
  proposalLayer.addLayer(marker);priorityMarkers.set(p.id,marker);
 }
 for(const f of visiblePlan){
  const p=f.properties,li=document.createElement('li'),b=document.createElement('button'),n=document.createElement('span'),v=document.createElement('span');n.textContent='#'+p.rank+' · '+nm(p);v.textContent=t('adjustedGain')+': '+num(p.adjustedGain[idx],1)+' '+priorityUnit();v.title=marginalLabel()+': −'+num(p.redReduction[idx],1)+' '+priorityUnit();b.append(n,v);b.onclick=()=>{if(!$('proposals').checked){$('proposals').checked=true;map.addLayer(proposalLayer)}const m=priorityMarkers.get(p.id);m.openPopup();};li.append(b);list.append(li);
 }
 if($('proposals').checked){if(!map.hasLayer(proposalLayer))map.addLayer(proposalLayer);}else if(map.hasLayer(proposalLayer))map.removeLayer(proposalLayer);
}
$('proposal-budget').onchange=renderPriorities;
$('priority-mode').onchange=loadPriorities;
$('apartment-mode').onchange=()=>{const q=new URLSearchParams(location.search);if(apartmentMode())q.set('weight','apartments');else q.delete('weight');history.replaceState(null,'','?'+q);map.closePopup();clearSelection();loadPriorities();loadHouseData();};
$('house-links').onchange=drawHouseLinks;
$('proposals').onchange=()=>{$('proposals').checked?map.addLayer(proposalLayer):map.removeLayer(proposalLayer);};
function LBounds(){return L.latLngBounds([]);}
let failed=false;
$('lang').onchange=()=>{lang=$('lang').value;const q=new URLSearchParams(location.search);q.set('lang',lang);history.replaceState(null,'','?'+q);setlang();};
$('limit').onchange=()=>{if($('priority-mode').value==='limit')loadPriorities();render();};
$('base').onchange=()=>{$('base').checked?map.addLayer(base):map.removeLayer(base);};
$('crossings').onchange=()=>{updateCrossingMarkers();updateSelectedCrossings();};
for(const id of ['crossing-weights','crossing-catchment-radius','crossing-catchment-metric'])$(id).onchange=crossingWeightSettings;
$('reset').onclick=()=>map.fitBounds([[55.5569494,48.7235616],[55.9538704,49.4521040]]);
$('fold').onclick=()=>{const hidden=$('panel').hidden=!$('panel').hidden;$('fold').textContent=hidden?'+':'−';$('fold').setAttribute('aria-expanded',String(!hidden));};
setlang();
fetch('crossings.geojson',{cache:'no-cache'}).then(r=>{if(!r.ok)throw Error(r.status);return r.json()}).then(d=>{if(d.type!=='FeatureCollection'||!d.features?.length||!d.osmTimestamp)throw Error('Invalid GeoJSON');if(!['crossing-route-graph-v3','crossing-route-graph-v4','crossing-route-graph-v5','crossing-route-graph-v6','crossing-route-graph-v7','crossing-route-graph-v8','crossing-route-graph-v9','crossing-route-graph-v10'].includes(d.model)||!d.routes?.length)throw Error('Old graph data');data=d;featureById=new Map(data.features.map(f=>[f.properties.id,f]));routeById=new Map(data.routes.map(r=>[r.id,r]));crossingPoints=collectCrossingPoints(data.features);crossingsLayer.clearLayers();crossingRadius=0;render();updateCrossingMarkers()}).catch(e=>{console.warn(e);failed=true;render();});

function loadPriorities(){
 updateMethods();
 const token=++priorityRequest,objective=$('priority-mode').value==='limit'?Number($('limit').value):0;
 const weighted=apartmentMode(),url=priorityFile(objective,weighted);
 $('download-proposals').href=url;priorityData=null;priorityFailed=false;renderPriorities();
 fetch(url,{cache:'no-cache'}).then(r=>{if(!r.ok)throw Error(r.status);return r.json()}).then(d=>{
  if(token!==priorityRequest)return;
  if(d.model!==priorityModel(weighted)||weighted&&!(d.weightTotal>0)||!d.complete||!d.features||!d.limits||(d.objective||0)!==objective)throw Error('Incomplete priority analysis');
  priorityData=d;renderPriorities();
 }).catch(e=>{if(token!==priorityRequest)return;console.warn(e);priorityFailed=true;renderPriorities()});
}
loadPriorities();
loadHouseData();
loadCrossingWeights();

