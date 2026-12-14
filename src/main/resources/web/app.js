'use strict';

/* Yomgaq: local GeoJSON layers. No external map requests until the user enables tiles. */
(() => {
  const $ = (selector) => document.querySelector(selector);
  const $$ = (selector) => [...document.querySelectorAll(selector)];
  const state = {
    summary: null, profile: 'STRICT', metric: 'connectivity', islandColors: false, tab: 'overview', layers: new Map(), controllers: new Map(),
    enabled: new Set(['districts', 'roads', 'network', 'buildings', 'entrances']),
    from: null, to: null, picking: null, routeController: null, routeVersion: 0,
    districtFeatures: new Map(), entranceFeatures: [], layerProfiles: new Map(), cityBounds: null, initialFit: false, requestCount: 0, failures: new Set(),
  };
  const colors = { CONFIRMED: '#20866e', UNKNOWN: '#bb8b34', LIMITED: '#ca7651', BLOCKED: '#bd5360', UNCONNECTED: '#bd5360' };
  const statusNames = { CONFIRMED: 'По сведениям доступно', UNKNOWN: 'Недостаточно сведений', LIMITED: 'Есть ограничения', BLOCKED: 'Известный барьер', UNCONNECTED: 'Нет подключения к графу' };
  const layerNames = { districts: 'районы', cells: 'квартальная сетка', roads: 'улицы', network: 'пешеходная сеть', buildings: 'здания', entrances: 'входы', transit: 'транспорт', gaps: 'разрывы' };
  const minimumZoom = { districts: 0, cells: 12, roads: 0, network: 12, buildings: 15, entrances: 16, transit: 12, gaps: 14 };
  const profileNotes = {
    STRICT: 'Проходы с неизвестными условиями исключены. Работоспособность лифта требует актуальных сведений.',
    POTENTIAL: 'Включены проходы с неизвестными условиями. Этот сценарий показывает возможную связь и требует проверки.',
    ASSISTED: 'Дополнительно включены проходы с ограничениями. Необходимая помощь и возможность прохода требуют проверки.',
    WALK: 'Сравнение с обычной ходьбой, включая лестницы. Такой маршрут не считается инклюзивным.',
  };
  const number = (value) => Number.isFinite(Number(value)) && value !== null && value !== '' ? Number(value) : null;
  const count = (value) => number(value) === null ? '—' : new Intl.NumberFormat('ru-RU').format(Number(value));
  const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const pct = (value, fractional = true) => {
    const n = number(value); if (n === null) return '—';
    const v = n * (fractional ? 100 : 1);
    if (v > 0 && v < 0.01) return '<0,01%';
    return new Intl.NumberFormat('ru-RU', { maximumFractionDigits: v < 1 ? 2 : 1 }).format(v) + '%';
  };
  const metres = (value) => {
    const n = number(value); if (n === null) return '—';
    return n >= 1000 ? new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 2 }).format(n / 1000) + ' км' : count(Math.round(n)) + ' м';
  };
  const ratio = (value) => number(value) === null ? '—' : new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 3 }).format(Number(value)) + ' ×';
  const date = (value) => {
    if (!value) return 'Не указано';
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? String(value) : parsed.toLocaleString('ru-RU', { timeZone: 'Europe/Moscow', day: 'numeric', month: 'short', year: 'numeric' });
  };
  const normalizedStatus = (properties) => String(properties.status || properties.accessibility || 'UNKNOWN').toUpperCase();
  const networkPermitted = (properties) => properties.walkAllowed !== false && (normalizedStatus(properties) === 'CONFIRMED' || state.profile === 'POTENTIAL' && normalizedStatus(properties) === 'UNKNOWN');
  function networkColor(properties) {
    const status = normalizedStatus(properties), component = number(properties.component ?? properties[state.profile === 'STRICT' ? 'componentStrict' : 'componentPotential']);
    if (!state.islandColors || !networkPermitted(properties) || component === null || component < 0) return colors[status] || colors.UNKNOWN;
    return 'hsl(' + Math.round((component * 137.508 + 205) % 360) + ', 57%, ' + (38 + component % 3 * 6) + '%)';
  }
  const reasonLabels = {
    wheelchair_yes: 'В OSM отмечена доступность для коляски.', wheelchair_designated: 'Путь обозначен как предназначенный для колясок.',
    wheelchair_no: 'В OSM отмечено отсутствие доступности для коляски.', wheelchair_limited: 'В OSM отмечена ограниченная доступность.',
    wheelchair_evidence_missing: 'Нет отметки о доступности для коляски.', steps_without_confirmed_inline_wheelchair_ramp: 'Лестница без подтверждённого подходящего пандуса на этом пути.',
    elevator_requires_current_equipment_observation: 'Для лифта требуется актуальное наблюдение о работе.', kerb_height_missing: 'Высота бордюра не указана.',
    crossing_kerbs_not_confirmed: 'Бордюры перехода не описаны достаточно подробно.', opening_hours_not_evaluated: 'Режим работы не проверен для времени прохода.',
    facility_not_operational_in_osm: 'По сведениям OSM объект не действует.', locked: 'Проход отмечен как закрытый.', width_is_estimated: 'Ширина указана приблизительно.',
    smoothness_intermediate: 'Качество поверхности может затруднять самостоятельный проход.', conveyor_or_escalator_not_wheelchair_path: 'Эскалатор или движущийся проход не считается путём для коляски.',
    revolving_door_requires_check: 'Вращающаяся дверь требует проверки.', ford_requires_assessment: 'Брод требует отдельной оценки.',
    INFERRED_CONNECTION_REQUIRES_SURVEY: 'Предполагаемое подключение требует обследования.', INFERRED_CONNECTION: 'Подход восстановлен геометрически, а не подтверждён топологией OSM.',
    NO_NEARBY_PATH: 'Подходящий путь рядом не найден.', FOOT_ACCESS_RESTRICTED: 'Пешеходный доступ ограничен.',
    SIDEWALK_WITHOUT_SEPARATE_GEOMETRY: 'Тротуар указан тегом дороги, его отдельная геометрия отсутствует.',
    ELEVATOR_LEVELS_UNMAPPED: 'Уровни лифта не обозначены.', ELEVATOR_WAY_REQUIRES_EXPLICIT_LEVEL_TOPOLOGY: 'Для лифта требуется явная связь между уровнями.',
    AMBIGUOUS_WAY_LEVEL: 'Уровень пути неоднозначен.', PEDESTRIAN_AREA_BOUNDARY_ONLY: 'Для площади моделируется только обозначенная граница.',
    UNCERTAIN_OBSTACLE_GEOMETRY: 'Геометрия препятствия не позволяет подтвердить подход.', CITY_BOUNDARY_CLIPPED_VERTEX: 'Участок обрезан границей города.',
    STATIC_TRANSIT_NO_TIMETABLE: 'Транспортные связи рассчитаны без расписания.', RIDE_DISTANCE_STRAIGHT_LINE_ESTIMATE: 'Длина поездки оценена по прямой между платформами.',
    STOP_POSITION_IS_NOT_BOARDING_PLATFORM: 'Точка остановки транспорта сама по себе не задаёт место посадки.',
    TRANSIT_ROUTE_WITHOUT_ORDERED_BOARDING_PLATFORMS: 'В маршруте не задана последовательность платформ посадки.', PLATFORM_RELATION_NOT_MODELED: 'Геометрия этой платформы пока не моделируется.',
  };
  const reasonText = (reason) => {
    const raw = typeof reason === 'string' ? reason : reason?.message || reason?.reason || reason?.code || JSON.stringify(reason);
    if (reasonLabels[raw]) return reasonLabels[raw];
    const prefixes = { equipment_observation_missing: 'Нет наблюдения о работе оборудования', equipment_observation_expired_or_future: 'Наблюдение устарело или датировано будущим', equipment_reported_out_of_service: 'Есть сообщение о неисправности', equipment_source_not_authoritative: 'Источник наблюдения не подтверждён', equipment_operation_unknown: 'Работоспособность неизвестна', equipment_working_observed: 'Работа оборудования подтверждена наблюдением', physical_barrier: 'Физическое препятствие', barrier_clearance_not_confirmed: 'Проходимость ограждения не подтверждена', surface_requires_assessment: 'Поверхность требует оценки', surface_unrecognised: 'Свойства покрытия не распознаны', smoothness_unsuitable: 'Неподходящее качество поверхности', kerb_not_flush_or_lowered: 'Бордюр не понижен до подходящего уровня', kerb_height_unmeasured: 'Высота бордюра не измерена', entrance_not_available_for_regular_bidirectional_access: 'Вход не предназначен для обычного прохода в обе стороны', access_restricted: 'Доступ ограничен', foot_restricted: 'Пешеходный доступ ограничен' };
    for (const [prefix, label] of Object.entries(prefixes)) if (raw.startsWith(prefix + ':')) return label + ': ' + raw.slice(prefix.length + 1);
    if (raw.startsWith('CONNECTOR_CROSSES_')) return 'Предполагаемый подход пересекает препятствие: ' + ({ ROAD: 'проезжую часть', WATER: 'воду', BUILDING: 'здание', BARRIER: 'ограждение' }[raw.slice(18)] || raw.slice(18));
    if (raw.includes('_below_minimum:')) return 'Ширина ниже порога модели: ' + raw.split('_below_minimum:')[1];
    if (raw.includes('_above_maximum:')) return 'Параметр выше порога модели: ' + raw.replace('_above_maximum:', ' = ');
    if (raw.includes('_not_evaluated')) return 'Условие прохода требует отдельной проверки: ' + raw.replace('_not_evaluated', '');
    return raw;
  };
  const reasonArray = (value) => Array.isArray(value) ? value.map(reasonText) : value ? [reasonText(value)] : [];
  const scoreColor = (score) => {
    const n = number(score); if (n === null) return '#cbd3c4';
    return n < 20 ? '#dfab94' : n < 40 ? '#e5cca6' : n < 60 ? '#cdd9a2' : n < 80 ? '#8fbd97' : '#3b927c';
  };

  if (typeof L === 'undefined') {
    $('#snapshotLabel').textContent = 'Не удалось загрузить локальный модуль карты';
    $('#mapStatus').textContent = 'Проверьте, что сервер отдаёт vendor/leaflet/leaflet.js';
    $('#statusDot').classList.add('error');
    return;
  }

  const map = L.map('map', { zoomControl: false, preferCanvas: true, minZoom: 9, maxZoom: 20, attributionControl: true }).setView([55.794, 49.112], 12);
  L.control.zoom({ position: 'topright' }).addTo(map);
  L.control.scale({ position: 'bottomleft', imperial: false, maxWidth: 100 }).addTo(map);
  map.attributionControl.setPrefix('<a href="https://leafletjs.com" target="_blank" rel="noopener">Leaflet</a>');
  map.attributionControl.addAttribution('© <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> · ODbL');
  ['districts', 'cells', 'roads', 'buildings', 'network', 'gaps', 'transit', 'entrances', 'route'].forEach((name, i) => {
    map.createPane(name); map.getPane(name).style.zIndex = String(210 + i * 25);
  });
  const routeLayer = L.layerGroup().addTo(map);
  const endpointLayer = L.layerGroup().addTo(map);
  const basemap = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19, crossOrigin: true, attribution: '', detectRetina: false });
  let basemapErrorAt = 0;
  basemap.on('tileerror', () => { if (Date.now() - basemapErrorAt > 12000) { toast('Онлайн-подложка недоступна. Слои городского графа продолжают работать.'); basemapErrorAt = Date.now(); } });

  let toastTimer;
  function toast(message, duration = 4500) {
    const element = $('#toast'); element.textContent = message; element.hidden = false;
    clearTimeout(toastTimer); toastTimer = setTimeout(() => { element.hidden = true; }, duration);
  }
  async function api(url, signal) {
    const response = await fetch(url, { signal, headers: { Accept: 'application/json' } });
    if (!response.ok) {
      let detail = '';
      try { const body = await response.json(); detail = body.message || body.error || ''; } catch (_) { /* An error may be plain text. */ }
      throw new Error(detail || 'Сервер вернул HTTP ' + response.status);
    }
    return response.json();
  }
  function loading(delta) {
    state.requestCount = Math.max(0, state.requestCount + delta);
    $('#mapLoading').classList.toggle('visible', state.requestCount > 0);
  }
  function switchTab(name) {
    state.tab = name;
    $$('[data-tab]').forEach((button) => { const active = button.dataset.tab === name; button.setAttribute('aria-selected', String(active)); button.tabIndex = active ? 0 : -1; });
    $$('.tab-panel').forEach((panel) => { panel.hidden = panel.id !== 'panel-' + name; });
    $('.sidebar-scroll').scrollTop = 0;
  }
  function setProfile(profile) {
    state.profile = profile;
    state.districtFeatures.clear(); $('#featureCard').hidden = true;
    $$('[data-profile]').forEach((button) => { const active = button.dataset.profile === profile; button.classList.toggle('active', active); button.setAttribute('aria-pressed', String(active)); });
    $('#profileExplanation').textContent = profile === 'STRICT' ? 'Только проходы с достаточными сведениями о доступности для модели.' : 'Добавлены проходы без достаточных сведений. Их доступность требует проверки.';
    $('#mapScenario').textContent = profile === 'STRICT' ? 'Строгий сценарий' : 'Потенциальный сценарий';
    $('#routeProfile').value = profile; $('#routeProfileNote').textContent = profileNotes[profile];
    renderSummary(); refreshLayers();
    if (state.from && state.to) buildRoute();
  }
  function metricScale() { return state.summary?.mapMetrics?.detour || { goodRatio: 1, badRatio: 3, minimumPairs: 5 }; }
  function metricData(properties) {
    const scenario = state.profile === 'STRICT' ? 'strict' : 'potential';
    let value, score = null, pairs = null;
    if (state.metric === 'detour') {
      value = number(properties[scenario + 'CircuityP90']); pairs = number(properties[scenario + 'ReachablePairs']) || 0;
      const scale = metricScale();
      if (value !== null && pairs >= scale.minimumPairs) score = Math.max(0, Math.min(100, (scale.badRatio - value) / (scale.badRatio - scale.goodRatio) * 100));
    } else {
      value = number(properties[state.metric === 'coverage' ? 'entranceMappingCoverage' : scenario + 'PairConnectivity']);
      if (value !== null) score = Math.max(0, Math.min(100, value * 100));
    }
    if (properties.metric === state.metric && properties.score !== undefined) score = number(properties.score);
    return { value, score, pairs, label: state.metric === 'detour' ? ratio(value) : pct(value) };
  }
  function updateMetricLegend() {
    const detour = state.metric === 'detour', coverage = state.metric === 'coverage', scale = metricScale();
    $('#districtMetricLabel').textContent = detour ? 'Обход / прямая' : coverage ? 'Зданий со входом' : 'Связность';
    $('#legendMetric').textContent = detour ? 'Обход / прямая · P90 выборки' : coverage ? 'Доля зданий с входами в OSM' : 'Связность пар входов в районе';
    $('#legendLow').textContent = detour ? '≥ ' + ratio(scale.badRatio) : '0%';
    $('#legendHigh').textContent = detour ? ratio(scale.goodRatio) : '100%';
    $('#metricNote').textContent = detour ? 'P90 отношения пути к прямой для успешных пар выборки. Цвет — от ' + scale.minimumPairs + ' пар; без маршрута пары в P90 не входят.' : coverage ? 'Доля зданий хотя бы с одним нанесённым входом. Это полнота картографирования, а не доступность.' : 'Доля пар известных входов, связанных в обоих направлениях.';
  }
  function setMetric(metric) {
    state.metric = metric; state.districtFeatures.clear(); $('#featureCard').hidden = true;
    for (const name of ['districts', 'cells']) { if (state.layers.has(name)) { map.removeLayer(state.layers.get(name)); state.layers.delete(name); } fetchLayer(name); }
    renderSummary(); updateMetricLegend();
  }

  async function loadSummary() {
    $('#refreshData').classList.add('loading');
    try {
      state.summary = await api('/api/summary');
      state.failures.delete('summary');
      $('#statusDot').className = 'status-dot ready';
      renderSummary();
    } catch (error) {
      state.failures.add('summary');
      $('#statusDot').className = 'status-dot error';
      $('#snapshotLabel').textContent = 'Нет связи с городским набором данных';
      $('#connectivityContext').textContent = 'Сводка пока недоступна. Обновите сведения после загрузки данных.';
      $('#districtList').innerHTML = '<p class="empty-note error-note">Не удалось получить список районов.</p>';
      $('#warningsList').innerHTML = '<p class="empty-note error-note">' + esc(error.message) + '</p>';
      toast('Не удалось загрузить сводку: ' + error.message, 7000);
    } finally { $('#refreshData').classList.remove('loading'); }
  }
  function renderSummary() {
    const summary = state.summary; if (!summary) return;
    const c = summary.counts || {}, m = summary.metrics || {}, strict = state.profile === 'STRICT';
    const connectivity = strict ? m.strictPairConnectivity : m.potentialPairConnectivity;
    $('#connectivityValue').textContent = pct(connectivity);
    $('#connectivityBar').style.width = Math.max(0, Math.min(100, (number(connectivity) || 0) * 100)) + '%';
    $('#connectivityContext').textContent = strict ? 'Связь в обоих направлениях. Неизвестные проходы исключены.' : 'Связь с учётом неизвестных проходов. Доступность не подтверждена.';
    $('#entranceCount').textContent = count(c.entrances);
    $('#islandCount').textContent = count(strict ? c.strictComponents : c.potentialComponents);
    $('#connectedCount').textContent = count(strict ? c.strictConnectedEntrances : c.potentialConnectedEntrances);
    $('#mappingNote').textContent = number(m.entranceMappingCoverage) !== null ? 'Входы отмечены у ' + pct(m.entranceMappingCoverage) + ' зданий. Остальные здания остаются пробелом данных.' : 'Отсутствие входов или тегов в OSM не доказывает отсутствие доступной среды.';
    const timestamp = summary.source?.timestamp || summary.snapshot || summary.generatedAt;
    $('#snapshotLabel').textContent = 'Снимок OSM · ' + date(timestamp);
    $('#mapScope').textContent = summary.scope || 'Муниципальная граница · OSM';
    const districts = [...(summary.districts || [])];
    $('#districtList').innerHTML = districts.length ? districts.map((district) => {
      const detail = metricData(district);
      return '<button class="district-row" data-district="' + esc(district.name) + '"><span>' + esc(district.name) + '</span><span class="mini-track"><span style="width:' + Math.max(0, Math.min(100, detail.score || 0)) + '%;background:' + scoreColor(detail.score) + '"></span></span><strong>' + (detail.score === null ? '—' : esc(detail.label)) + '</strong></button>';
    }).join('') : '<p class="empty-note">В наборе пока нет районов для сравнения.</p>';
    const warnings = summary.warnings || [];
    $('#warningsList').innerHTML = warnings.length ? warnings.map((warning) => '<div class="warning-item">' + (number(warning.count) !== null ? '<strong>' + count(warning.count) + '</strong> ' : '') + esc(warning.message || warning.code || reasonText(warning)) + '</div>').join('') : '<p class="empty-note">Автоматических предупреждений нет. Это не заменяет проверку условий на месте.</p>';
    const source = summary.source || {};
    const sourceRows = [ ['Город', summary.city || 'Казань'], ['Снимок', date(timestamp)], ['Зданий', count(c.buildings)], ['Входов в OSM', count(c.entrances)], ['Зданий без входа', count(c.buildingsWithoutEntrances)], ['Узлов графа', count(c.graphVertices)], ['Рёбер графа', count(c.graphEdges)], ['Маршрутов ОТ', count(c.transitRoutes)], ['Маршрутов с доступным транспортом по OSM', count(c.vehicleConfirmedTransitRoutes)] ];
    if (source.sha256) sourceRows.push(['SHA-256', source.sha256]);
    $('#sourceDetails').innerHTML = sourceRows.map(([key, value]) => '<dt>' + esc(key) + '</dt><dd>' + esc(value) + '</dd>').join('');
    if (source.url && /^https?:\/\//.test(source.url)) $('#sourceDetails').insertAdjacentHTML('beforeend', '<dt>Первоисточник</dt><dd><a href="' + esc(source.url) + '" target="_blank" rel="noopener">Открыть источник ↗</a></dd>');
    const policyLabels = { minWidthM: ['Мин. ширина', ' м'], maxInclinePercent: ['Макс. уклон', '%'], maxKerbM: ['Макс. бордюр', ' м'], maxSnapM: ['Поиск подхода', ' м'], sampleRadiusM: ['Радиус пар', ' м'], maxSamplePairs: ['Лимит пар', ''], longDetourRatio: ['Длинный обход', ' ×'], longDetourExtraM: ['Лишнее расстояние', ' м'], randomSeed: ['Seed выборки', ''] };
    $('#policyDetails').innerHTML = Object.entries(summary.policy || {}).map(([key, value]) => '<dt>' + esc(policyLabels[key]?.[0] || key) + '</dt><dd>' + esc(value) + esc(policyLabels[key]?.[1] || '') + '</dd>').join('') || '<dt>Параметры</dt><dd>Не переданы сервером</dd>';
    if (summary.limits?.length) $('#limitsList').innerHTML = summary.limits.map((limit) => '<li>' + esc(reasonText(limit)) + '</li>').join('');
    updateMetricLegend();
  }

  function featureScore(properties) {
    return metricData(properties).score;
  }
  function lineStyle(name, feature) {
    const p = feature.properties || {}, z = map.getZoom(), status = normalizedStatus(p);
    if (name === 'districts' || name === 'cells') {
      const score = featureScore(p);
      return { color: name === 'districts' ? '#8aa381' : '#a3b99b', weight: name === 'districts' ? 1.3 : .65, opacity: .7, fillColor: scoreColor(score), fillOpacity: name === 'districts' ? .29 : .38, dashArray: score === null ? '4 5' : null };
    }
    if (name === 'buildings') return { color: p.missingEntrances ? '#b9aa8e' : '#8ca582', weight: .7, fillColor: p.missingEntrances ? '#e6dfcf' : '#d9e3cf', fillOpacity: .72, opacity: .9 };
    if (name === 'roads') {
      const kind = p.highway || p.kind;
      const major = ['motorway', 'trunk', 'primary', 'secondary', 'tertiary'].includes(kind);
      return { color: major ? '#aebca6' : '#c7d0bf', weight: major ? (z >= 14 ? 3.2 : 1.7) : (z >= 15 ? 1.8 : .7), opacity: .65, lineCap: 'round' };
    }
    if (name === 'gaps') return { color: '#b86779', weight: 2, dashArray: '4 6', opacity: .85 };
    if (name === 'transit') return { color: '#6c87ad', weight: 2.8, dashArray: status === 'CONFIRMED' ? null : '6 5', opacity: .75 };
    const excluded = name === 'network' && !networkPermitted(p);
    return { color: name === 'network' ? networkColor(p) : colors[status] || colors.UNKNOWN, weight: z < 14 ? 1 : z < 16 ? 1.6 : 2.8, opacity: z < 14 ? .45 : .85, dashArray: excluded ? '5 4' : p.kind === 'connector' || p.connection === 'INFERRED' ? '3 4' : null, lineCap: 'round' };
  }
  function pointStyle(name, feature) {
    const p = feature.properties || {}, status = normalizedStatus(p), c = colors[status] || colors.UNKNOWN;
    if (name === 'transit') return { radius: 4.8, fillColor: '#eaf0f8', fillOpacity: 1, color: '#657eaa', weight: 1.8 };
    if (name === 'gaps') return { radius: 5, fillColor: '#f8ecef', fillOpacity: 1, color: '#ba687a', weight: 1.8 };
    if (name === 'network') return { radius: 4, fillColor: networkColor(p), fillOpacity: .9, color: networkColor(p), weight: 1.6, dashArray: networkPermitted(p) ? null : '3 3' };
    return { radius: map.getZoom() >= 18 ? 5.6 : 4, fillColor: p.connection === 'INFERRED' ? '#fffaf1' : c, fillOpacity: 1, color: p.connection === 'UNCONNECTED' ? colors.UNCONNECTED : c, weight: p.connection === 'INFERRED' ? 2 : 1.3 };
  }
  function renderLayer(name, collection) {
    if (state.layers.has(name)) map.removeLayer(state.layers.get(name));
    const layer = L.geoJSON(collection, {
      pane: name,
      interactive: name !== 'roads',
      style: (feature) => lineStyle(name, feature),
      pointToLayer: (feature, latlng) => L.circleMarker(latlng, { ...pointStyle(name, feature), pane: name }),
      onEachFeature: (feature, part) => {
        const p = feature.properties || {};
        if (name === 'districts') {
          state.districtFeatures.set(p.name, { feature, layer: part });
          if (p.name) part.bindTooltip(esc(p.name.replace(/\s+район$/i, '')), { permanent: true, direction: 'center', className: 'district-label', interactive: false });
        }
        if (name !== 'roads') part.on('click', (event) => { L.DomEvent.stopPropagation(event); selectFeature(name, feature); });
        if (name === 'entrances') part.bindTooltip(esc(p.address || p.name || 'Вход ' + entranceId(feature)), { direction: 'top', offset: [0, -4] });
        if (name === 'transit' && p.name) part.bindTooltip(esc(p.name), { direction: 'top' });
      },
    }).addTo(map);
    state.layers.set(name, layer);
    state.layerProfiles.set(name, state.profile);
    if (name === 'entrances') { state.entranceFeatures = collection.features; renderEntranceList(); }
    if (name === 'districts' && layer.getBounds().isValid()) {
      state.cityBounds = layer.getBounds();
      if (!state.initialFit) { state.initialFit = true; map.fitBounds(state.cityBounds, { padding: [35, 35], maxZoom: 12 }); }
    }
  }
  async function fetchLayer(name) {
    state.controllers.get(name)?.abort();
    if (!state.enabled.has(name) || map.getZoom() < (minimumZoom[name] || 0)) {
      if (state.layers.has(name)) { map.removeLayer(state.layers.get(name)); state.layers.delete(name); }
      if (name === 'entrances') { state.entranceFeatures = []; renderEntranceList(); }
      return;
    }
    if (state.layers.has(name) && state.layerProfiles.get(name) !== state.profile) { map.removeLayer(state.layers.get(name)); state.layers.delete(name); }
    const controller = new AbortController(); state.controllers.set(name, controller);
    const params = new URLSearchParams({ name, profile: state.profile, metric: state.metric, zoom: String(map.getZoom()) });
    if (name !== 'districts') { const b = map.getBounds(); params.set('bbox', [b.getWest(), b.getSouth(), b.getEast(), b.getNorth()].map((v) => v.toFixed(6)).join(',')); }
    loading(1);
    try {
      const data = await api('/api/layer?' + params, controller.signal);
      if (controller.signal.aborted || !state.enabled.has(name)) return;
      if (data.type !== 'FeatureCollection' || !Array.isArray(data.features)) throw new Error('Неверный формат GeoJSON');
      renderLayer(name, data);
      state.failures.delete(name);
      if (data.truncated || data.meta?.truncated) toast('Видимая область содержит много объектов. Увеличьте карту для подробностей.');
    } catch (error) {
      if (error.name !== 'AbortError') { state.failures.add(name); console.warn('Yomgaq layer ' + name + ': ' + error.message); }
    } finally { loading(-1); updateMapStatus(); }
  }
  function updateMapStatus() {
    const loaded = [...state.layers.values()].reduce((sum, layer) => sum + layer.getLayers().length, 0);
    const failed = [...state.failures].filter((name) => name !== 'summary' && state.enabled.has(name));
    $('#mapStatus').textContent = failed.length ? 'Не загружены: ' + failed.map((name) => layerNames[name] || name).join(', ') + ' · нажмите обновление' : count(loaded) + ' объектов в видимой области · масштаб ' + map.getZoom();
    for (const name of ['network', 'buildings', 'entrances']) {
      const hint = $('#hint-' + name), tooFar = map.getZoom() < minimumZoom[name];
      hint.classList.toggle('needs-zoom', tooFar);
      hint.textContent = tooFar ? 'Увеличьте до масштаба ' + minimumZoom[name] : { network: 'Тротуары и дворовые проезды', buildings: 'Контуры зданий из OSM', entrances: 'Нажмите для выбора маршрута' }[name];
    }
  }
  function refreshLayers() {
    updateMapStatus();
    Promise.allSettled(Object.keys(layerNames).map(fetchLayer));
  }
  let moveTimer;
  map.on('moveend', () => { clearTimeout(moveTimer); moveTimer = setTimeout(refreshLayers, 220); });

  function entranceId(feature) { return String(feature.properties?.id ?? feature.id ?? feature.properties?.osmId ?? ''); }
  function entranceLabel(feature) { const p = feature.properties || {}; return p.address || (p.name && p.name !== 'Вход' ? p.name : 'Вход ' + entranceId(feature)); }
  function renderEntranceList() {
    const term = $('#entranceSearch').value.toLocaleLowerCase('ru-RU').trim(), select = $('#entranceSelect'), previous = select.value;
    const matches = state.entranceFeatures.filter((feature) => (entranceLabel(feature) + ' ' + entranceId(feature)).toLocaleLowerCase('ru-RU').includes(term));
    select.innerHTML = matches.slice(0, 300).map((feature) => '<option value="' + esc(entranceId(feature)) + '">' + esc(entranceLabel(feature)) + '</option>').join('');
    if (matches.some((feature) => entranceId(feature) === previous)) select.value = previous;
    $('#listFrom').disabled = !select.value; $('#listTo').disabled = !select.value;
    $('#entranceListHint').textContent = !state.entranceFeatures.length ? 'Увеличьте карту до масштаба 16 и включите слой входов.' : matches.length > 300 ? 'Показаны первые 300 из ' + count(matches.length) + '. Уточните фильтр или приблизьте карту.' : 'В видимой области: ' + count(matches.length) + ' входов.';
  }
  function showFeature(title, eyebrow, status, rows, reasons, note, actions, source) {
    $('#featureContent').innerHTML = '<span class="eyebrow">' + esc(eyebrow) + '</span><h2>' + esc(title) + '</h2>' + (status ? '<span class="feature-status ' + esc(status) + '"><i class="legend-dot" style="background:' + (colors[status] || colors.UNKNOWN) + '"></i>' + esc(statusNames[status] || status) + '</span>' : '') + '<dl>' + rows.filter((row) => row[1] !== undefined && row[1] !== null && row[1] !== '').map(([key, value]) => '<dt>' + esc(key) + '</dt><dd>' + esc(value) + '</dd>').join('') + '</dl>' + (note ? '<p>' + esc(note) + '</p>' : '') + (reasons.length ? '<div class="feature-reasons"><ul>' + reasons.map((reason) => '<li>' + esc(reason) + '</li>').join('') + '</ul></div>' : '') + (actions || '') + (source || '');
    $('#featureCard').hidden = false;
  }
  function osmLink(properties, fallbackType) {
    const id = String(properties.osmId || properties.id || '').replace(/^(node|way|relation):/, ''), type = properties.osmType || (String(properties.id || '').split(':')[0]) || fallbackType;
    if (!/^\d+$/.test(id) || !['node', 'way', 'relation'].includes(type)) return '';
    return '<a class="feature-source" href="https://www.openstreetmap.org/' + type + '/' + id + '" target="_blank" rel="noopener">Исходный объект в OSM ↗</a>';
  }
  function selectFeature(name, feature) {
    const p = feature.properties || {}, status = normalizedStatus(p), reasons = reasonArray(p.reasons || p.reason);
    if (name === 'entrances' && state.picking) { chooseEndpoint(state.picking, feature); return; }
    if (name === 'entrances') {
      const connections = { DIRECT: 'Прямая связь в OSM', INFERRED: 'Предполагаемый подход', UNCONNECTED: 'Связь не найдена' };
      const component = state.profile === 'STRICT' ? p.componentStrict : p.componentPotential;
      showFeature(entranceLabel(feature), 'ВХОДНАЯ ГРУППА', status, [['OSM ID', entranceId(feature)], ['Подключение', connections[p.connection] || p.connection || 'Неизвестно'], ['Остров графа', number(component) !== null && Number(component) >= 0 ? '#' + component : 'Не определён'], ['Здание', Array.isArray(p.buildingIds) ? p.buildingIds.join(', ') : p.buildingId]], reasons, p.connection === 'INFERRED' ? 'Близость к пути не подтверждает проход. Предполагаемое соединение требует проверки.' : '', '<div class="feature-actions"><button id="featureFrom">А · Отсюда</button><button id="featureTo">Б · Сюда</button></div>', osmLink(p, 'node'));
      $('#featureFrom').onclick = () => chooseEndpoint('from', feature);
      $('#featureTo').onclick = () => chooseEndpoint('to', feature);
    } else if (name === 'districts' || name === 'cells') {
      const strict = state.profile === 'STRICT';
      const scenario = strict ? 'strict' : 'potential', detail = metricData(p);
      const rows = [['Связность пар', pct(p[scenario + 'PairConnectivity'])], ['Входов', count(p.entrances)], ['Подключено', count(strict ? p.strictConnected ?? p.connected : p.potentialConnected ?? p.connected)], ['Зданий со входом', pct(p.entranceMappingCoverage)], ['Островов', count(p[scenario + 'EntranceComponents'] ?? p.components)]];
      if (state.metric === 'detour' || p[scenario + 'CircuityP90'] !== undefined) rows.push(['P90: путь / прямая', ratio(p[scenario + 'CircuityP90'])], ['P90: к обычной ходьбе', ratio(p[scenario + 'RatioP90'])], ['Успешных пар', count(p[scenario + 'ReachablePairs'])], ['Всего в выборке', count(p.sampledPairs)]);
      const note = state.metric === 'detour' ? 'Статистика только по успешным парам выборки. ' + (detail.score === null ? 'Для цвета нужно не менее ' + metricScale().minimumPairs + ' успешных пар. ' : '') + 'Удлинение к обычной ходьбе и обход относительно прямой — разные показатели.' : detail.score === null ? 'Недостаточно данных для показателя. Серый цвет не означает нулевую доступность.' : state.metric === 'coverage' ? 'Доля зданий с нанесёнными входами описывает полноту карты, а не условия прохода.' : 'Показатель рассчитан по входам, известным модели. Отсутствующие входы остаются пробелом карты.';
      showFeature(p.name || 'Квартальная ячейка', name === 'districts' ? 'РАЙОН КАЗАНИ' : 'ЛОКАЛЬНАЯ СВЯЗНОСТЬ', null, rows, reasons, note);
    } else if (name === 'buildings') {
      showFeature(p.address || p.name || 'Здание', 'КОНТУР ИЗ OSM', null, [['Входов в OSM', count(p.entrances)], ['OSM ID', p.osmId || p.id]], reasons, p.missingEntrances ? 'У здания не отмечены входы. Модель не может оценить его подключения.' : 'Каждый отмеченный вход рассматривается как отдельный объект подключения.', '', osmLink(p, 'way'));
    } else if (name === 'network') {
      showFeature(p.name || ({ footway: 'Пешеходный путь', steps: 'Лестница', elevator: 'Лифт', connector: 'Предполагаемый подход', path: 'Дорожка', service: 'Внутриквартальный проезд', crossing: 'Переход' }[p.kind || p.highway]) || 'Участок пешеходного графа', 'ПЕШЕХОДНАЯ СЕТЬ', status, [['Длина', metres(p.lengthM || p.distanceM)], ['Тип', p.kind || p.highway], ['Остров графа', !networkPermitted(p) ? 'Путь исключён из сценария' : number(p.component) !== null && Number(p.component) >= 0 ? '#' + p.component : 'Не определён']], reasons, 'Условия основаны на тегах карты и правилах выбранной модели.', '', osmLink(p, 'way'));
    } else if (name === 'transit') {
      showFeature(p.name || p.ref || 'Общественный транспорт', 'ТРАНСПОРТНАЯ СВЯЗЬ', status, [['Тип', p.mode || p.kind], ['Маршрут', p.ref]], reasons, 'Для доступной поездки должны быть связаны подход, посадка, транспорт и выход на другой стороне.', '', osmLink(p, 'node'));
    } else {
      showFeature(p.name || 'Возможное место разрыва', 'ТРЕБУЕТ ПРОВЕРКИ', null, [['Расстояние', metres(p.distanceM)], ['От входа', p.entranceId || p.from], ['До объекта', p.to]], reasons, 'Линия обозначает диагностическую гипотезу. Она не добавляет подтверждённого прохода в сеть.');
    }
  }

  function startPicking(which) {
    state.picking = which; switchTab('route');
    $('#pickBannerText').textContent = which === 'from' ? 'Выберите начальный вход · А' : 'Выберите конечный вход · Б';
    $('#pickBanner').hidden = false;
    $('.map-panel').classList.add('picking');
    $('#pickFrom').classList.toggle('picking', which === 'from'); $('#pickTo').classList.toggle('picking', which === 'to');
    state.enabled.add('entrances'); $('[data-layer="entrances"]').checked = true;
    if (map.getZoom() < 16) { map.setZoom(16); toast('Карта увеличена: выберите точку входа.'); } else fetchLayer('entrances');
    if (window.innerWidth <= 760) $('#sidebar').classList.remove('is-open');
  }
  function cancelPicking() {
    state.picking = null; $('#pickBanner').hidden = true; $('.map-panel').classList.remove('picking');
    $('#pickFrom').classList.remove('picking'); $('#pickTo').classList.remove('picking');
  }
  function chooseEndpoint(which, feature) {
    if (!entranceId(feature)) { toast('У этого входа нет идентификатора для маршрута.'); return; }
    const other = which === 'from' ? state.to : state.from;
    if (other && entranceId(other) === entranceId(feature)) { toast('Выберите другой вход: начало и конец совпадают.'); return; }
    state[which] = feature; cancelPicking(); switchTab('route');
    $('#featureCard').hidden = true; renderEndpoints();
    if (state.from && state.to) { if (window.innerWidth <= 760) $('#sidebar').classList.add('is-open'); buildRoute(); }
    else { toast(which === 'from' ? 'Начало выбрано. Теперь выберите конечный вход.' : 'Конец выбран. Теперь выберите начальный вход.'); }
  }
  function renderEndpoints() {
    $('#fromLabel').textContent = state.from ? entranceLabel(state.from) : 'Выбрать вход на карте';
    $('#toLabel').textContent = state.to ? entranceLabel(state.to) : 'Выбрать вход на карте';
    $('#buildRoute').disabled = !state.from || !state.to;
    $('#clearRoute').hidden = !state.from && !state.to;
    endpointLayer.clearLayers();
    [['from', 'А'], ['to', 'Б']].forEach(([key, label]) => {
      const feature = state[key]; if (!feature || feature.geometry?.type !== 'Point') return;
      const [lon, lat] = feature.geometry.coordinates;
      L.marker([lat, lon], { icon: L.divIcon({ html: label, className: 'route-marker ' + (key === 'to' ? 'end' : ''), iconSize: [28, 28], iconAnchor: [14, 14] }), zIndexOffset: 900, keyboard: true, title: label + ': ' + entranceLabel(feature) }).addTo(endpointLayer);
    });
  }
  function clearRoute() {
    state.routeVersion++; state.routeController?.abort(); state.from = null; state.to = null;
    cancelPicking(); renderEndpoints(); routeLayer.clearLayers();
    $('#routeResult').innerHTML = '<div class="route-placeholder"><svg><use href="#i-route"/></svg><h3>Выберите два входа</h3><p>В карточке входа нажмите «Отсюда» или «Сюда».</p></div>';
  }
  async function buildRoute() {
    if (!state.from || !state.to) return;
    state.routeController?.abort(); state.routeController = new AbortController();
    const version = ++state.routeVersion, controller = state.routeController;
    const profile = $('#routeProfile').value;
    const params = new URLSearchParams({ from: entranceId(state.from), to: entranceId(state.to), profile, transit: String($('#routeTransit').checked) });
    $('#routeResult').innerHTML = '<div class="route-busy">Ищем связь между входами…</div>';
    $('#buildRoute').disabled = true; routeLayer.clearLayers();
    try {
      const result = await api('/api/route?' + params, controller.signal);
      if (version !== state.routeVersion) return;
      const props = result.type === 'Feature' ? result.properties || {} : result;
      const reasons = reasonArray(props.reasons || props.reason || props.warnings);
      if (props.found === false) {
        $('#routeResult').innerHTML = '<div class="route-not-found"><h3>Связь в этом сценарии не найдена</h3><p>Известный модели граф не соединяет эти входы при выбранных условиях. Это не доказывает отсутствие физического пути.</p>' + (reasons.length ? '<div class="route-reasons"><ul>' + reasons.map((reason) => '<li>' + esc(reason) + '</li>').join('') + '</ul></div>' : '') + '</div>';
        return;
      }
      const raw = result.type === 'Feature' ? result : result.geometry || result.route?.geometry || result.feature;
      const feature = raw?.type === 'Feature' || raw?.type === 'FeatureCollection' ? raw : raw?.type ? { type: 'Feature', properties: {}, geometry: raw } : null;
      if (!feature) throw new Error('Сервер не передал геометрию маршрута');
      const line = L.geoJSON(feature, { pane: 'route', style: { color: profile === 'STRICT' ? '#205a47' : '#97743c', weight: 6, opacity: .95, dashArray: profile === 'STRICT' ? null : '10 5', lineCap: 'round' } }).addTo(routeLayer);
      if (line.getBounds().isValid()) map.fitBounds(line.getBounds(), { padding: [55, 55], maxZoom: 18 });
      const details = [['По прямой', metres(props.straightDistanceM ?? props.directDistanceM)], ['Обход / прямая', ratio(props.circuityRatio)], ['К обычной ходьбе', ratio(props.detourRatio)], ['Лишнее к обычной ходьбе', number(props.extraDistanceM) === null ? null : metres(props.extraDistanceM)], ['Транспорт', props.transitUsed === undefined ? null : props.transitUsed ? 'Используется' : 'Пешком']].filter(([, value]) => value !== null && value !== '—');
      $('#routeResult').innerHTML = '<div class="route-success"><h3>' + (profile === 'STRICT' ? 'Найден путь по строгому сценарию' : profile === 'WALK' ? 'Маршрут обычной ходьбы' : 'Найден условный путь') + '</h3><div class="route-distance">' + esc(metres(props.distanceM ?? props.route?.distanceM)) + '</div><p>' + esc(profileNotes[profile]) + '</p>' + (details.length ? '<dl>' + details.map(([key, value]) => '<dt>' + esc(key) + '</dt><dd>' + esc(value) + '</dd>').join('') + '</dl>' : '') + '</div>' + (reasons.length ? '<div class="route-reasons"><strong>Условия и неопределённость</strong><ul>' + reasons.map((reason) => '<li>' + esc(reason) + '</li>').join('') + '</ul></div>' : '');
    } catch (error) {
      if (error.name !== 'AbortError' && version === state.routeVersion) $('#routeResult').innerHTML = '<div class="route-not-found"><h3>Расчёт временно недоступен</h3><p>' + esc(error.message) + '</p><p>Повторите попытку кнопкой «Найти путь».</p></div>';
    } finally { if (version === state.routeVersion) $('#buildRoute').disabled = !state.from || !state.to; }
  }

  $$('[data-tab]').forEach((button, index, buttons) => {
    button.onclick = () => switchTab(button.dataset.tab);
    button.onkeydown = (event) => {
      if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return;
      event.preventDefault();
      const next = event.key === 'Home' ? 0 : event.key === 'End' ? buttons.length - 1 : (index + (event.key === 'ArrowRight' ? 1 : -1) + buttons.length) % buttons.length;
      switchTab(buttons[next].dataset.tab); buttons[next].focus();
    };
  });
  $$('[data-profile]').forEach((button) => { button.onclick = () => setProfile(button.dataset.profile); });
  $('#mapMetric').onchange = () => setMetric($('#mapMetric').value);
  $('#islandColorsToggle').onchange = (event) => {
    state.islandColors = event.target.checked;
    state.layers.get('network')?.eachLayer((part) => part.setStyle(part.feature.geometry.type === 'Point' ? pointStyle('network', part.feature) : lineStyle('network', part.feature)));
    $('#islandLegend').hidden = !state.islandColors;
  };
  $$('[data-layer]').forEach((input) => { input.onchange = () => { if (input.checked) state.enabled.add(input.dataset.layer); else state.enabled.delete(input.dataset.layer); fetchLayer(input.dataset.layer); }; });
  $('#basemapToggle').onchange = (event) => { if (event.target.checked) basemap.addTo(map); else map.removeLayer(basemap); };
  $('#fitCity').onclick = () => { if (state.cityBounds) map.fitBounds(state.cityBounds, { padding: [35, 35], maxZoom: 12 }); else map.setView([55.794, 49.112], 12); };
  $('#refreshData').onclick = async () => { await loadSummary(); refreshLayers(); };
  $('#closeFeature').onclick = () => { $('#featureCard').hidden = true; };
  $('#pickFrom').onclick = () => startPicking('from'); $('#pickTo').onclick = () => startPicking('to');
  $('#entranceSearch').oninput = renderEntranceList;
  $('#entranceSelect').onchange = () => { $('#listFrom').disabled = !$('#entranceSelect').value; $('#listTo').disabled = !$('#entranceSelect').value; };
  for (const [id, which] of [['listFrom', 'from'], ['listTo', 'to']]) $('#' + id).onclick = () => { const feature = state.entranceFeatures.find((entry) => entranceId(entry) === $('#entranceSelect').value); if (feature) chooseEndpoint(which, feature); };
  $('#cancelPick').onclick = cancelPicking;
  $('#buildRoute').onclick = buildRoute; $('#clearRoute').onclick = clearRoute;
  $('#swapRoute').onclick = () => { [state.from, state.to] = [state.to, state.from]; renderEndpoints(); if (state.from && state.to) buildRoute(); };
  $('#routeProfile').onchange = () => { $('#routeProfileNote').textContent = profileNotes[$('#routeProfile').value]; if (state.from && state.to) buildRoute(); };
  $('#routeTransit').onchange = () => { if (state.from && state.to) buildRoute(); };
  $('#legendToggle').onclick = () => { const button = $('#legendToggle'), expanded = button.getAttribute('aria-expanded') !== 'true'; button.setAttribute('aria-expanded', String(expanded)); $('#legendBody').hidden = !expanded; };
  $('#openSidebar').onclick = () => $('#sidebar').classList.add('is-open');
  $('#closeSidebar').onclick = () => $('#sidebar').classList.remove('is-open');
  $('#districtList').onclick = (event) => {
    const button = event.target.closest('[data-district]'); if (!button) return;
    const district = state.districtFeatures.get(button.dataset.district);
    if (!district) { toast('Геометрия района ещё не загружена.'); return; }
    map.fitBounds(district.layer.getBounds(), { padding: [45, 45], maxZoom: 14 }); selectFeature('districts', district.feature);
    if (window.innerWidth <= 760) $('#sidebar').classList.remove('is-open');
  };
  document.addEventListener('keydown', (event) => { if (event.key === 'Escape') { cancelPicking(); $('#featureCard').hidden = true; $('#sidebar').classList.remove('is-open'); } });
  map.on('click', () => { if (!state.picking) $('#featureCard').hidden = true; });
  loadSummary(); refreshLayers();
})();
