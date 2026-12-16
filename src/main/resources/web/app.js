'use strict';

/* Local WMS context + exact raster analysis. No external basemap requests. */
(() => {
  const $ = (selector) => document.querySelector(selector);
  const $$ = (selector) => [...document.querySelectorAll(selector)];
  const TILE_SIZE = 256, POLL_MS = 2000, STATUS_BATCH = 24;
  const state = {
    summary: null, rasterSummary: null, profile: 'POTENTIAL', analysisLayer: 'connectivity', cellPixels: 64, opacity: .8,
    tab: 'overview', enabled: new Set(), layers: new Map(), controllers: new Map(), entranceFeatures: [],
    from: null, to: null, picking: null, routeController: null, routeVersion: 0,
    cityBounds: null, initialFit: false, interacted: false, moving: false, requests: 0, failures: new Set(),
    raster: null, rasterGeneration: 0, rasterTiles: new Map(), tileStates: new Map(), tileRevisions: new Map(),
    pollTimer: null, statusController: null, pollError: '', minIndexZoom: 12, maxZoom: 19,
    summaryController: null, rasterSummaryController: null, datasetKey: null,
    selectedCell: null, cellController: null, basePending: new Set(), baseErrors: new Set(),
  };
  const colors = { CONFIRMED: '#20866e', UNKNOWN: '#bb8b34', LIMITED: '#ca7651', BLOCKED: '#bd5360', UNCONNECTED: '#bd5360' };
  const statusNames = { CONFIRMED: 'По сведениям доступно', UNKNOWN: 'Недостаточно сведений', LIMITED: 'Есть ограничения', BLOCKED: 'Известный барьер', UNCONNECTED: 'Нет подключения к графу' };
  const profileNames = { STRICT: 'строгий', POTENTIAL: 'потенциальный', ASSISTED: 'с помощью', WALK: 'обычная ходьба' };
  const profileNotes = {
    STRICT: 'Неизвестные и ограниченные проходы исключены. Для лифта нужны актуальные сведения о работе.',
    POTENTIAL: 'Включены проходы с неизвестными условиями. Их доступность требует проверки.',
    ASSISTED: 'Включены проходы с ограничениями. Необходимая помощь и возможность прохода требуют проверки.',
    WALK: 'Сравнение с обычной ходьбой, включая лестницы. Этот сценарий не подтверждает инклюзивную доступность.',
  };
  const analysisNames = { connectivity: 'Связность пешком', connectivity_transit: 'Пешком и транспорт', elbow_walk: 'К обычной ходьбе', elbow_air: 'Относительно прямой' };
  const layerNames = { districts: 'границы районов', network: 'теги участков', buildings: 'здания', entrances: 'входы', transit: 'транспорт', gaps: 'подходы' };
  const minimumZoom = { districts: 9, network: 16, buildings: 16, entrances: 16, transit: 14, gaps: 16 };
  const number = (value) => value !== null && value !== undefined && value !== '' && Number.isFinite(Number(value)) ? Number(value) : null;
  const count = (value) => number(value) === null ? '—' : new Intl.NumberFormat('ru-RU').format(Number(value));
  const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const pct = (value) => number(value) === null ? '—' : new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 1 }).format(Number(value) * 100) + '%';
  const metres = (value) => {
    const n = number(value); if (n === null) return '—';
    return Math.abs(n) >= 1000 ? new Intl.NumberFormat('ru-RU', { maximumFractionDigits: Math.abs(n) >= 100000 ? 0 : 2 }).format(n / 1000) + ' км' : count(Math.round(n)) + ' м';
  };
  const ratio = (value) => number(value) === null ? '—' : new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 3 }).format(Number(value)) + ' ×';
  const date = (value) => {
    if (!value || value === 'unknown') return 'Не указано';
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? String(value) : parsed.toLocaleString('ru-RU', { timeZone: 'Europe/Moscow', day: 'numeric', month: 'short', year: 'numeric' });
  };
  function wheelchairLink(p) {
    if (p.status==='BLOCKED') return ['#b72a42','Вход закрыт или есть барьер'];
    if (p.connection==='UNCONNECTED') return ['#69778a','Связь не найдена'];
    if (p.connectedStrict===true && p.status==='CONFIRMED') return ['#007357','Связь подтверждена'];
    if (p.connectedPotential===true) return ['#d18306','Связь не подтверждена'];
    return p.connectedAssisted===true ? ['#7841a8','Только с помощью'] : ['#69778a','Связь не найдена'];
  }
  const normalizedStatus = (properties) => String(properties.status || properties.accessibility || 'UNKNOWN').toUpperCase();
  const isIndex = (layer = state.analysisLayer) => layer === 'elbow_walk' || layer === 'elbow_air';
  const tileId = ({ z, x, y }) => z + '/' + x + '/' + y;
  const jobKey = (coords, profile = state.profile, cellPixels = state.cellPixels) => profile + '|' + cellPixels + '|' + tileId(coords);
  const setText = (selector, text) => { const e = $(selector); if (e.textContent !== String(text)) e.textContent = text; };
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

  if (typeof L === 'undefined') {
    setText('#snapshotLabel', 'Локальный модуль карты не загружен');
    setText('#mapStatus', 'Не удалось открыть карту. Проверьте загрузку Leaflet.');
    $('#statusDot').classList.add('error');
    return;
  }
  const map = L.map('map', { zoomControl: false, preferCanvas: true, minZoom: 9, maxZoom: 19, zoomSnap: 1, attributionControl: true }).setView([55.794, 49.112], 12);
  const panes = { base: 200, analysis: 260, city: 280, districts: 290, buildings: 310, network: 330, gaps: 340, transit: 350, entrances: 370, selection: 390, route: 410 };
  Object.entries(panes).forEach(([name, z]) => { map.createPane(name); map.getPane(name).style.zIndex = String(z); });
  map.getPane('analysis').style.pointerEvents = 'none'; map.getPane('selection').style.pointerEvents = 'none';
  L.control.zoom({ position: 'topright' }).addTo(map);
  L.control.scale({ position: 'bottomleft', imperial: false, maxWidth: 100 }).addTo(map);
  map.attributionControl.setPrefix('<a href="https://leafletjs.com" target="_blank" rel="noopener">Leaflet</a>');
  map.attributionControl.addAttribution('© <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> · ODbL');
  const base = L.tileLayer.wms('/wms', { layers: 'osm_technical', version: '1.3.0', format: 'image/png', transparent: false, crs: L.CRS.EPSG3857, pane: 'base', minZoom: 9, maxZoom: 19, noWrap: true, keepBuffer: 1, updateWhenIdle: true, detectRetina: false });
  base.on('tileloadstart', (e) => { state.basePending.add(tileId(e.coords)); updateMapStatus(); });
  base.on('tileload', (e) => { state.basePending.delete(tileId(e.coords)); state.baseErrors.delete(tileId(e.coords)); updateMapStatus(); });
  base.on('tileerror', (e) => { state.basePending.delete(tileId(e.coords)); state.baseErrors.add(tileId(e.coords)); updateMapStatus(); });
  base.on('tileunload', (e) => { state.basePending.delete(tileId(e.coords)); state.baseErrors.delete(tileId(e.coords)); });
  map.createPane('repair'); map.getPane('repair').style.cssText = 'z-index:420;pointer-events:none';
  const repairs = L.tileLayer.wms('/wms', {layers:'repair_priority', version:'1.3.0', format:'image/png', transparent:true, crs:L.CRS.EPSG3857, pane:'repair', minZoom:9, maxZoom:19, noWrap:true});
  const repairKinds = {kerb:'Бордюр',width:'Ширина прохода',steps:'Лестница',incline:'Уклон',surface:'Покрытие',unknown:'Причина требует проверки'};
  let repairData, repairPopup, requestId=0;
  $('#residentMode').onchange=()=>$('#showRepairs').onchange();
  const decimal = v => Number(v).toLocaleString('ru-RU',{maximumFractionDigits:3});
  function showRepair(p, fly) {
    const point = [p.lat,p.lon];
    if (fly) map.setView(point,17);
    const q=p.resident;
    const gain = q ? '<p>По сети № '+p.networkRank+' · по квартирам № '+p.rank+'</p>'+
      (q.improved?'<p>Взвешенный индекс '+ratio(q.before)+' → '+ratio(q.after)+'<br>Эффект / затраты '+decimal(q.score)+'</p>':
      q.restored?'<p>Новые связи с учётом квартир / затраты '+decimal(q.restored/p.cost)+'</p>':'<p>Недостаточно данных</p>') : p.improved ? '<p>Средний индекс для '+p.improved+' улучшенных направленных пар<br><strong>'+ratio(p.before)+' → '+ratio(p.after)+'</strong></p><p>Суммарное снижение '+decimal(p.score*p.cost)+'<br>Эффект / затраты <strong>'+decimal(p.score)+'</strong></p>' :
      '<p>Впервые доступны <strong>'+p.restored+'</strong> направленных пар. До ремонта индекс не определён.</p>';
    const osm='https://www.openstreetmap.org/way/'+Number(p.way);
    repairPopup=L.popup({maxWidth:300}).setLatLng(point).setContent('<strong>№ '+p.rank+' · '+esc(repairKinds[p.kind])+'</strong><br>'+metres(p.length)+' · '+decimal(p.cost)+' усл. ед.'+gain+
      '<small>Сценарий POTENTIAL · один ремонт<br>'+esc(p.reasons.join(', '))+'</small><br><a href="'+osm+'" target="_blank" rel="noopener">Участок OSM '+Number(p.way)+'</a><br>'+p.lat.toFixed(6)+', '+p.lon.toFixed(6)).openOn(map);
    $('#repairSelect').value=String(p.rank);
  }
  $('#showRepairs').onchange=async function(){
    const token=++requestId,weighted=$('#residentMode').checked;
    map.removeLayer(repairs);if(repairPopup)map.closePopup(repairPopup);
    $('#repairSelect').length=1;
    $('#repairInfo').hidden=!this.checked;
    if(!this.checked){map.removeLayer(repairs);if(repairPopup)map.closePopup(repairPopup);return;}
    setText('#repairCount','Загрузка рейтинга…');
    try {
      const response=await api('/api/repair-priority'+(weighted?'?weight=flats':''));
      if(token!==requestId||!this.checked)return;
      repairData=response;
      repairs.setParams({layers:weighted?'repair_priority_flats':'repair_priority'},true);
      const select=$('#repairSelect');
      select.length=1;
      for(const p of repairData.points) select.add(new Option('№ '+p.rank+' · '+repairKinds[p.kind]+' · '+(p.resident&&!p.resident.improved&&!p.resident.restored?'Недостаточно данных':p.restored?'+'+decimal(p.resident?.restored??p.restored):decimal(p.score)),p.rank));
      const improved=repairData.points.filter(p=>p.improved).length;
      setText('#repairCount', improved+' участков сокращают путь, ещё '+(repairData.points.length-improved)+' восстанавливают связь.');
      repairs.addTo(map);
    }catch(e){if(token===requestId)setText('#repairCount',e.message);}
  };
  repairs.on('tileerror',()=>setText('#repairCount','Не удалось загрузить часть слоя WMS.'));
  $('#repairSelect').onchange=function(){if(this.value)showRepair(repairData.points[Number(this.value)-1],true);};
  const routeLayer = L.layerGroup().addTo(map), endpointLayer = L.layerGroup().addTo(map), selectionLayer = L.layerGroup().addTo(map);
  let toastTimer, vectorTimer;
  function toast(message, duration = 5000) {
    $('#toast').textContent = message; $('#toast').hidden = false;
    clearTimeout(toastTimer); toastTimer = setTimeout(() => { $('#toast').hidden = true; }, duration);
  }
  function busy(delta) { state.requests = Math.max(0, state.requests + delta); updateMapStatus(); }
  async function api(url, signal, quiet = false) {
    if (!quiet) busy(1);
    try {
      const response = await fetch(url, { signal, headers: { Accept: 'application/json' }, cache: 'no-store' });
      let body;
      try { body = await response.json(); } catch (_) { throw new Error('Сервер передал ответ, который не удалось прочитать.'); }
      if (!response.ok) throw new Error(body.message || body.error || 'HTTP ' + response.status);
      return body;
    } finally { if (!quiet) busy(-1); }
  }
  function switchTab(name) {
    state.tab = name;
    $$('[data-tab]').forEach((button) => { const active = button.dataset.tab === name; button.setAttribute('aria-selected', String(active)); button.tabIndex = active ? 0 : -1; });
    $$('.tab-panel').forEach((panel) => { panel.hidden = panel.id !== 'panel-' + name; });
    $('.sidebar-scroll').scrollTop = 0;
    if (name === 'route') enableEntrances(false);
  }
  function setProfile(profile) {
    if (isIndex() && profile === 'WALK') profile = 'POTENTIAL';
    $('#analysisProfile').value = profile;
    if (state.profile === profile) return;
    state.profile = profile; $('#analysisProfile').value = profile; state.rasterSummary = null;
    $('#routeProfile').value = profile; $('#routeProfileNote').textContent = profileNotes[profile];
    closeCell(); $('#featureCard').hidden = true;
    updateAnalysisControls(); renderNetworkSummary(); rebuildRaster(); refreshLayers(); loadRasterSummary();
    if (state.from && state.to) buildRoute();
  }
  function setAnalysisLayer(layer) {
    if (!Object.hasOwn(analysisNames, layer)) return;
    state.analysisLayer = layer;
    if (isIndex() && state.profile === 'WALK') {
      state.profile = 'POTENTIAL'; state.rasterSummary = null; $('#analysisProfile').value = state.profile;
      $('#routeProfile').value = state.profile; $('#routeProfileNote').textContent = profileNotes[state.profile];
      loadRasterSummary(); refreshLayers();
      toast('Индексы обходов рассчитаны для профилей доступности. Выбран потенциальный сценарий.');
    }
    updateAnalysisControls(); renderNetworkSummary(); rebuildRaster();
  }
  function updateAnalysisControls() {
    const index = isIndex();
    $('#analysisProfile').value = state.profile;
    $('#analysisProfile option[value="WALK"]').disabled = index;
    setText('#profileExplanation', profileNotes[state.profile] + (index ? ' Обычная ходьба служит ориентиром сравнения.' : ''));
    $$('[name="analysisLayer"]').forEach((input) => { input.checked = input.value === state.analysisLayer; });
    $('#indexControls').hidden = !index; $('#inspectCenter').hidden = !index;
    setText('#mapLayerTitle', analysisNames[state.analysisLayer]);
    setText('#mapScenario', profileNames[state.profile] + (state.profile === 'WALK' ? '' : ' сценарий'));
    const below = map.getZoom() < state.minIndexZoom;
    $('#indexZoomHint').hidden = !index || !below;
    setText('#indexZoomText', 'Обходы доступны с масштаба ' + state.minIndexZoom + '. Увеличьте карту для расчёта ячеек.');
    $('#calculationStatus').hidden = below;
    updateCellSizePreview(); updateLegend(); renderRasterProgress();
  }
  function updateCellSizePreview() {
    const z = map.getZoom(), p = map.project(map.getCenter(), z), half = state.cellPixels / 2;
    const left = map.unproject(L.point(p.x - half, p.y), z), right = map.unproject(L.point(p.x + half, p.y), z);
    setText('#cellSizePreview', 'Сейчас около ' + metres(left.distanceTo(right)) + ' по стороне. Размер на местности меняется с масштабом.');
  }
  function updateLegend() {
    const index = isIndex(), walk = state.analysisLayer === 'elbow_walk';
    const palette = state.rasterSummary?.palette || {};
    $('#legendRamp').className = 'color-ramp ' + (index ? 'index-ramp' : 'network-ramp');
    $('#indexLegend').hidden = !index;
    setText('#legendTitle', index ? (walk ? 'Среднее: путь профиля / обычный путь' : 'Среднее: путь профиля / прямая') : 'Длина сети внутри острова');
    setText('#legendLow', index ? ratio(palette.elbow?.lowAt ?? 1) : metres(palette.connectivity?.redAtM ?? 20));
    setText('#legendMiddle', index ? ratio(palette.elbow?.middleAt ?? 2) : '10 км');
    setText('#legendHigh', index ? '≥ ' + ratio(palette.elbow?.highAt ?? 3) : metres(palette.connectivity?.greenAtM ?? 5000000));
    setText('#legendExplanation', index ? 'Нажмите ячейку: коэффициенты, все пары и отдельный учёт недостижимости.' : 'Единая логарифмическая шкала. Изолированные входы — красные.');
    setText('#hatchLabel', 'Нет коэффициента. ' + (walk ? 'Обычный путь есть, путь профиля не найден' : 'Есть пары без пути выбранного профиля'));
  }
  async function loadSummary() {
    state.summaryController?.abort(); const controller = new AbortController(); state.summaryController = controller;
    try {
      const summary = await api('/api/summary', controller.signal);
      if (controller !== state.summaryController) return;
      state.summary = summary; state.failures.delete('summary'); renderSource();
      if (Array.isArray(summary.bounds) && summary.bounds.length === 4 && summary.bounds.every((v) => number(v) !== null)) {
        const [w, s, e, n] = summary.bounds; state.cityBounds = L.latLngBounds([s, w], [n, e]);
        if (!state.initialFit && !state.interacted) { state.initialFit = true; map.fitBounds(state.cityBounds, { padding: [35, 35], maxZoom: 12 }); }
      }
    } catch (error) {
      if (error.name !== 'AbortError') { state.failures.add('summary'); setText('#snapshotLabel', 'Сводка недоступна · нажмите обновление'); setText('#mappingNote', 'Полнота исходных данных пока неизвестна.'); }
    } finally { updateMapStatus(); }
  }
  async function loadRasterSummary() {
    state.rasterSummaryController?.abort(); const controller = new AbortController(); state.rasterSummaryController = controller;
    const profile = state.profile;
    try {
      const data = await api('/api/raster/summary?' + new URLSearchParams({ profile }), controller.signal);
      if (controller !== state.rasterSummaryController || profile !== state.profile) return;
      state.rasterSummary = data; state.failures.delete('rasterSummary');
      const nextKey = String(data.datasetId ?? '') + ':' + String(data.analysisVersion ?? '');
      const changed = state.datasetKey !== nextKey;
      state.datasetKey = nextKey;
      if (Number.isInteger(data.minIndexZoom) && data.minIndexZoom >= 9 && data.minIndexZoom <= 19) state.minIndexZoom = data.minIndexZoom;
      if (Number.isInteger(data.maxZoom) && data.maxZoom >= state.minIndexZoom && data.maxZoom <= 19) { state.maxZoom = data.maxZoom; map.setMaxZoom(data.maxZoom); }
      if (changed) { state.tileStates.clear(); state.tileRevisions.clear(); rebuildRaster(); }
      renderNetworkSummary(); renderSource(); updateAnalysisControls();
    } catch (error) {
      if (error.name !== 'AbortError' && profile === state.profile) {
        state.failures.add('rasterSummary'); state.rasterSummary = null; renderNetworkSummary();
        setText('#residualText', 'Сводка этого сценария недоступна. Обновите сведения; отсутствие ответа не означает отсутствие связи.');
      }
    } finally { updateMapStatus(); }
  }
  function renderNetworkSummary() {
    const data = state.rasterSummary, transit = state.analysisLayer === 'connectivity_transit';
    const network = (transit ? data?.transit : data?.walking) || {};
    setText('#networkSummaryTitle', transit ? 'Острова с учётом ОТ' : 'Пешеходные острова');
    setText('#summaryProfile', profileNames[state.profile]);
    for (const [selector, key] of [['#networkIslandTotal','islandCount'],['#networkIslandCount','networkIslandCount'],['#isolatedEntranceCount','isolatedEntranceIslands'],['#summaryEntranceCount','entranceCount'],['#largestIslandEntrances','largestIslandEntrances']]) setText(selector, count(network[key]));
    setText('#physicalNetworkLength', metres(network.physicalLengthM));
    setText('#walkingIslandCount', count(data?.walking?.islandCount)); setText('#transitIslandCount', count(data?.transit?.islandCount));
    const comparison = data?.comparison || {}, merged = number(comparison.mergedWalkingIslands ?? data?.transit?.mergedWalkingIslands);
    setText('#mergeDescription', merged === null ? 'Сравниваем острова одного сценария.' : 'Объединений пешеходных островов за счёт ОТ: ' + count(merged) + '. Направления движения учтены.');
    const remaining = number(comparison.remainingEntranceIslands);
    $('#residualNote').classList.toggle('connected-note', remaining === 1);
    setText('#residualTitle', remaining === null ? 'Связность с учётом транспорта' : remaining > 1 ? 'Нет связи пешком и ОТ' : remaining === 1 ? 'Одна группа входов в модели' : 'Нет входов для сравнения');
    setText('#residualText', remaining === null ? 'Загружаем сведения. Подъезд на автомобиле и доступность такси не моделируются.' : (remaining > 1 ? 'Остаётся ' + count(remaining) + ' раздельных групп входов по взаимной достижимости в выбранном сценарии. ' : remaining === 1 ? 'Все учтённые входы входят в одну группу выбранного сценария. ' : 'Нет групп входов для сравнения. ') + 'Подъезд на автомобиле и доступность такси не моделируются.');
  }
  function renderSource() {
    const summary = state.summary || {}, c = summary.counts || {}, source = summary.source || {}, raster = state.rasterSummary;
    const timestamp = source.timestamp || summary.snapshot || summary.generatedAt;
    if (state.summary) setText('#snapshotLabel', 'OSM · ' + date(timestamp));
    setText('#mappingNote', number(summary.metrics?.entranceMappingCoverage) !== null ? 'Входы нанесены у ' + pct(summary.metrics.entranceMappingCoverage) + ' зданий. Остальные остаются пробелом данных.' : 'Отсутствующий вход остаётся пробелом карты.');
    const rows = [['Город', summary.city || 'Казань'], ['Снимок OSM', date(timestamp)], ['Зданий', count(c.buildings)], ['Входов в OSM', count(c.entrances)], ['Зданий без входа', count(c.buildingsWithoutEntrances)], ['Узлов графа', count(c.graphVertices)], ['Рёбер графа', count(c.graphEdges)], ['Маршрутов ОТ', count(c.transitRoutes)], ['Маршрутов с доступным транспортом по OSM', count(c.vehicleConfirmedTransitRoutes)]];
    if (raster?.analysisVersion) rows.push(['Версия расчёта', raster.analysisVersion]);
    if (source.sha256) rows.push(['SHA-256', source.sha256]);
    $('#sourceDetails').innerHTML = rows.map(([k,v]) => '<dt>' + esc(k) + '</dt><dd>' + esc(v) + '</dd>').join('');
    if (source.url && /^https?:\/\//.test(source.url)) $('#sourceDetails').insertAdjacentHTML('beforeend', '<dt>Первоисточник</dt><dd><a href="' + esc(source.url) + '" target="_blank" rel="noopener">Открыть источник ↗</a></dd>');
    const context = raster?.context;
    setText('#contextCompleteness', !context ? 'Полнота контекстной подложки ещё не подтверждена.' : context.fallback ? 'Резервная подложка: полнота контекстной геометрии не подтверждена.' : context.contextGeometryComplete === true ? 'Проверка подложки: пропусков контекстной геометрии не зарегистрировано.' : 'Подложка неполная: часть отсутствующих или некорректных геометрий пропущена.');
    $('#contextCompleteness').classList.toggle('incomplete', context?.contextGeometryComplete !== true);
    const policyLabels = { minWidthM: ['Мин. ширина', ' м'], maxInclinePercent: ['Макс. уклон', '%'], maxKerbM: ['Макс. бордюр', ' м'], maxSnapM: ['Поиск подхода', ' м'], destinationAccessAuthorized: ['Право пользоваться конечным входом', ''] };
    $('#policyDetails').innerHTML = Object.entries(policyLabels).filter(([k]) => summary.policy?.[k] !== undefined).map(([k,[label,unit]]) => '<dt>' + esc(label) + '</dt><dd>' + esc(typeof summary.policy[k] === 'boolean' ? summary.policy[k] ? 'Предполагается' : 'Не предполагается' : summary.policy[k]) + unit + '</dd>').join('');
    const warnings = summary.warnings || [];
    $('#warningsList').innerHTML = warnings.length ? warnings.map((w) => '<div class="warning-item"><strong>' + count(w.count) + '</strong> ' + esc(w.message || w.code || '') + '</div>').join('') : '<p class="muted">' + (state.summary ? 'Предупреждений в сводке нет. Это не заменяет обследование.' : 'Сводка пока недоступна.') + '</p>';
    if (summary.limits?.length) $('#limitsList').innerHTML = summary.limits.map((v) => '<li>' + esc(reasonText(v)) + '</li>').join('');
  }
  function vectorProfile() { return state.profile === 'STRICT' ? 'STRICT' : 'POTENTIAL'; }
  function lineStyle(name, feature) {
    const p = feature.properties || {}, status = normalizedStatus(p);
    if (name === 'districts' || name === 'city') return { color: name === 'city' ? '#748f82' : '#7b8c79', weight: name === 'city' ? 1.3 : 1, fill: false, opacity: .65, dashArray: name === 'city' ? '5 7' : '3 6', interactive: false };
    if (name === 'buildings') return { color: p.missingEntrances ? '#a68763' : '#647b67', weight: 1, fillColor: p.missingEntrances ? '#e3d6bf' : '#d8e3d1', fillOpacity: .25 };
    if (name === 'transit') return { color: '#526f98', weight: 2, dashArray: '5 5', opacity: .7 };
    if (name === 'gaps') return { color: '#ad5263', weight: 2, dashArray: '3 5', opacity: .9 };
    return { color: colors[status] || colors.UNKNOWN, weight: 2.7, opacity: .85, dashArray: ['BLOCKED','LIMITED','UNKNOWN'].includes(status) || p.kind?.endsWith('_connection') ? '4 4' : null };
  }
  function pointStyle(name, feature) {
    const p = feature.properties || {};
    if (name === 'entrances') return { radius: map.getZoom() >= 18 ? 5.5 : 4.4, fillColor: wheelchairLink(p)[0], fillOpacity: .95, color: '#fffef8', weight: p.connection === 'INFERRED' ? 1.8 : 1.4, dashArray: p.connection === 'INFERRED' ? '2 2' : null };
    if (name === 'transit') return { radius: 4.8, fillColor: '#eaf0f8', fillOpacity: 1, color: '#526f98', weight: 1.6 };
    return { radius: 4, fillColor: colors[normalizedStatus(p)] || '#ad5263', fillOpacity: .9, color: '#fffef8', weight: 1 };
  }
  async function loadCityBoundary() {
    try {
      const data = await api('/api/layer?name=city&profile=STRICT', undefined, true);
      if (data.type === 'FeatureCollection') L.geoJSON(data, { pane: 'city', interactive: false, style: (f) => lineStyle('city', f) }).addTo(map);
    } catch (_) { /* The WMS and graph remain usable without the outline. */ }
  }
  function renderLayer(name, collection) {
    if (state.layers.has(name)) map.removeLayer(state.layers.get(name));
    const layer = L.geoJSON(collection, {
      pane: name, interactive: name !== 'districts', style: (f) => lineStyle(name, f),
      pointToLayer: (feature, latlng) => L.circleMarker(latlng, { ...pointStyle(name, feature), pane: name }),
      onEachFeature: (feature, part) => {
        const p = feature.properties || {};
        if (name === 'districts' && p.name) part.bindTooltip(esc(p.name.replace(/\s+район$/i, '')), { permanent: true, direction: 'center', className: 'district-label', interactive: false });
        if (name !== 'districts') part.on('click', (event) => { L.DomEvent.stopPropagation(event); selectFeature(name, feature); });
        if (name === 'entrances') part.bindTooltip(esc(entranceLabel(feature)), { direction: 'top', offset: [0, -4] });
      },
    }).addTo(map);
    state.layers.set(name, layer);
    if (name === 'entrances') { state.entranceFeatures = collection.features; renderEntranceList(); }
  }
  async function fetchLayer(name) {
    state.controllers.get(name)?.abort();
    if (!state.enabled.has(name) || map.getZoom() < minimumZoom[name]) {
      if (state.layers.has(name)) { map.removeLayer(state.layers.get(name)); state.layers.delete(name); }
      if (name === 'entrances') { state.entranceFeatures = []; renderEntranceList(); }
      updateMapStatus(); return;
    }
    const controller = new AbortController(); state.controllers.set(name, controller);
    const b = map.getBounds(), params = new URLSearchParams({ name, profile: vectorProfile(), zoom: String(map.getZoom()) });
    if (name !== 'districts') params.set('bbox', [b.getWest(), b.getSouth(), b.getEast(), b.getNorth()].map((v) => v.toFixed(6)).join(','));
    try {
      const data = await api('/api/layer?' + params, controller.signal);
      if (controller.signal.aborted || state.controllers.get(name) !== controller || !state.enabled.has(name)) return;
      if (data.type !== 'FeatureCollection' || !Array.isArray(data.features)) throw new Error('Неверный формат слоя');
      renderLayer(name, data); state.failures.delete(name);
      if (data.truncated) toast('Объектов больше лимита ответа. Увеличьте карту для полного списка входов в области.');
    } catch (error) { if (error.name !== 'AbortError') state.failures.add(name); }
    finally { updateMapStatus(); }
  }
  function refreshLayers() { Object.keys(layerNames).forEach(fetchLayer); }
  function enableEntrances(zoom) {
    state.enabled.add('entrances'); $('[data-layer="entrances"]').checked = true;
    if (zoom && map.getZoom() < 16) map.setZoom(16); else fetchLayer('entrances');
  }
  function updateMapStatus() {
    const index = isIndex(), z = map.getZoom();
    const rasterFailed = [...state.rasterTiles.values()].some((r) => r.coords.z === z && r.imageError);
    const failure = state.baseErrors.size ? 'Часть локальной подложки не загрузилась · ' : rasterFailed ? 'Часть аналитического слоя не загрузилась · ' : '';
    const instruction = state.picking ? 'Выберите вход' : index ? z < state.minIndexZoom ? 'Увеличьте карту для обходов' : 'Нажмите ячейку для подробностей' : 'Входы для маршрута — в разделе «Маршрут»';
    setText('#mapStatus', failure + instruction + ' · масштаб ' + z);
    const pending = state.requests > 0 || state.basePending.size > 0;
    $('#mapLoading').classList.toggle('visible', pending);
    setText('#mapLoadingText', state.basePending.size > 0 ? 'Локальная подложка…' : 'Загрузка данных…');
    $('#statusDot').className = 'status-dot ' + (state.failures.has('summary') || state.failures.has('rasterSummary') ? 'error' : state.summary && state.rasterSummary ? 'ready' : '');
    for (const name of ['network','buildings','entrances']) {
      const hint = $('#hint-' + name), tooFar = z < minimumZoom[name];
      hint.classList.toggle('needs-zoom', tooFar);
      hint.textContent = tooFar ? 'При масштабе ' + minimumZoom[name] + ' и крупнее' : state.failures.has(name) ? 'Не загрузилось · обновите сведения' : { network: 'Цвет состояния, не размера острова', buildings: 'Нажмите контур для сведений', entrances: 'Нажмите вход для маршрута' }[name];
    }
  }
  function entranceId(feature) { return String(feature?.properties?.id ?? feature?.id ?? ''); }
  function entranceLabel(feature) { const p = feature.properties || {}; return p.address || (p.name && p.name !== 'Вход' ? p.name : 'Вход ' + entranceId(feature)); }
  function renderEntranceList() {
    const term = $('#entranceSearch').value.toLocaleLowerCase('ru-RU').trim(), select = $('#entranceSelect'), previous = select.value;
    const matches = state.entranceFeatures.filter((feature) => (entranceLabel(feature) + ' ' + entranceId(feature)).toLocaleLowerCase('ru-RU').includes(term));
    select.innerHTML = matches.slice(0, 300).map((feature) => '<option value="' + esc(entranceId(feature)) + '">' + esc(entranceLabel(feature)) + '</option>').join('');
    if (matches.slice(0, 300).some((feature) => entranceId(feature) === previous)) select.value = previous;
    $('#listFrom').disabled = !select.value; $('#listTo').disabled = !select.value;
    setText('#entranceListHint', !state.entranceFeatures.length ? map.getZoom() < 16 ? 'Увеличьте карту до масштаба 16 для списка входов.' : 'В текущей области нет загруженных входов. Переместите карту или обновите сведения.' : matches.length > 300 ? 'Первые 300 из ' + count(matches.length) + '. Уточните фильтр или приблизьте карту.' : 'В видимой области: ' + count(matches.length) + ' входов.');
  }
  function showFeature(title, eyebrow, status, rows, reasons, note, actions = '', source = '') {
    closeCell();
    $('#featureContent').innerHTML = '<span class="eyebrow">' + esc(eyebrow) + '</span><h2>' + esc(title) + '</h2>' + (status ? '<span class="feature-status ' + esc(status) + '"><i style="background:' + (colors[status] || colors.UNKNOWN) + '"></i>' + esc(statusNames[status] || status) + '</span>' : '') + '<dl>' + rows.filter(([, value]) => value !== undefined && value !== null && value !== '').map(([key, value]) => '<dt>' + esc(key) + '</dt><dd>' + esc(value) + '</dd>').join('') + '</dl>' + (note ? '<p>' + esc(note) + '</p>' : '') + (reasons.length ? '<div class="feature-reasons"><ul>' + reasons.map((reason) => '<li>' + esc(reason) + '</li>').join('') + '</ul></div>' : '') + actions + source;
    $('#featureCard').hidden = false;
  }
  function osmLink(p, fallbackType) {
    const raw = String(p.osmId || p.id || ''), id = raw.replace(/^(node|way|relation):/, '');
    const type = p.osmType || (/^(node|way|relation):/.test(String(p.id)) ? String(p.id).split(':')[0] : fallbackType);
    return /^\d+$/.test(id) && ['node','way','relation'].includes(type) ? '<a class="feature-source" href="https://www.openstreetmap.org/' + type + '/' + id + '" target="_blank" rel="noopener">Объект в OpenStreetMap ↗</a>' : '';
  }
  function selectFeature(name, feature) {
    const p = feature.properties || {}, status = normalizedStatus(p), reasons = reasonArray(p.reasons);
    if (name === 'entrances' && state.picking) { chooseEndpoint(state.picking, feature); return; }
    if (name === 'entrances') {
      const connections = { DIRECT: 'Прямая связь в OSM', INFERRED: 'Предполагаемый подход', UNCONNECTED: 'Связь не найдена' };
      showFeature(entranceLabel(feature), 'ВХОДНАЯ ГРУППА', status, [['OSM ID', entranceId(feature)], ['Связь с сетью для коляски',wheelchairLink(p)[1]], ['Связь с графом', connections[p.connection] || p.connection], ['Здания', Array.isArray(p.buildingIds) ? p.buildingIds.join(', ') : null]], reasons, p.connection === 'INFERRED' ? 'Близость к пути не доказывает проход: подход требует обследования.' : 'Условия входа и условия дальнейшего пути оцениваются отдельно.', '<div class="feature-actions"><button id="featureFrom">А · Отсюда</button><button id="featureTo">Б · Сюда</button></div>', osmLink(p, 'node'));
      $('#featureFrom').onclick = () => chooseEndpoint('from', feature); $('#featureTo').onclick = () => chooseEndpoint('to', feature);
    } else if (name === 'buildings') {
      showFeature(p.address || p.name || 'Здание', 'КОНТУР ИЗ OSM', null, [['Входов в OSM', count(p.entrances)], ['OSM ID', p.id || p.osmId]], reasons, p.missingEntrances ? 'Входы не нанесены. Подключения этого здания не выдумываются.' : 'Каждый вход — отдельный объект подключения.', '', osmLink(p, 'way'));
    } else if (name === 'network') {
      showFeature(p.name || ({ footway: 'Пешеходный путь', steps: 'Лестница', elevator: 'Лифт', path: 'Дорожка', service: 'Дворовый проезд', entrance_connection: 'Подход к входу', platform_connection: 'Подход к платформе' }[p.kind]) || 'Участок графа', 'СВЕДЕНИЯ ОБ УЧАСТКЕ', status, [['Длина', metres(p.lengthM)], ['Тип', p.kind], ['Уровень', p.level]], reasons, 'Статус описывает теги и ограничения этого участка, цвет основного слоя — размер острова.', '', osmLink(p, 'way'));
    } else if (name === 'transit') {
      showFeature(p.name || 'Транспортная связь', 'ОБЩЕСТВЕННЫЙ ТРАНСПОРТ', status, [['Тип', p.kind], ['Маршрут', p.ref]], reasons, 'Нужны доступные подход, посадка, транспорт и выход. Расписание и фактический выпуск не проверены.', '', osmLink(p, 'node'));
    } else {
      showFeature('Предполагаемый подход', 'ТРЕБУЕТ ПРОВЕРКИ', status, [['Длина', metres(p.lengthM || p.distanceM)]], reasons, 'Геометрическая гипотеза не является подтверждённым проходом.');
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

  // Tile jobs are keyed by profile, zoom, tile and cell size. The two indices share a job.
  function visibleTiles() {
    const z = Math.round(map.getZoom());
    if (!isIndex() || z < state.minIndexZoom || z > state.maxZoom) return [];
    const bounds = map.getPixelBounds(), world = 2 ** z, result = [];
    const minX = Math.max(0, Math.floor(bounds.min.x / TILE_SIZE)), minY = Math.max(0, Math.floor(bounds.min.y / TILE_SIZE));
    const maxX = Math.min(world - 1, Math.floor((bounds.max.x - .000001) / TILE_SIZE)), maxY = Math.min(world - 1, Math.floor((bounds.max.y - .000001) / TILE_SIZE));
    for (let y = minY; y <= maxY; y++) for (let x = minX; x <= maxX; x++) result.push({ z, x, y });
    return result;
  }
  function rasterUrl(config, coords) {
    const revision = state.tileRevisions.get(jobKey(coords, config.profile, config.cellPixels)) || 0;
    return '/tiles/' + config.layer + '/' + config.profile + '/' + tileId(coords) + '.png?' + new URLSearchParams({ cellPixels: String(config.cellPixels), v: (config.datasetKey || 'initial') + '-' + revision });
  }
  function cancelRasterPolling() {
    clearTimeout(state.pollTimer); state.pollTimer = null;
    state.statusController?.abort(); state.statusController = null;
  }
  function rebuildRaster() {
    cancelRasterPolling(); closeCell(); state.pollError = '';
    const generation = ++state.rasterGeneration;
    if (state.raster) map.removeLayer(state.raster);
    state.rasterTiles.clear();
    const config = { layer: state.analysisLayer, profile: state.profile, cellPixels: state.cellPixels, datasetKey: state.datasetKey };
    const raster = L.tileLayer('', { pane: 'analysis', opacity: state.opacity, tileSize: TILE_SIZE, minZoom: isIndex() ? state.minIndexZoom : 9, maxZoom: state.maxZoom, maxNativeZoom: state.maxZoom, noWrap: true, keepBuffer: 0, updateWhenIdle: true, updateWhenZooming: false, detectRetina: false });
    raster.getTileUrl = (coords) => rasterUrl(config, coords);
    raster.on('tileloadstart', (event) => {
      if (generation !== state.rasterGeneration) return;
      state.rasterTiles.set(tileId(event.coords), { coords: event.coords, element: event.tile, loading: true, imageError: false, config });
      if (isIndex(config.layer)) scheduleStatusPoll(200);
    });
    raster.on('tileload', (event) => {
      if (generation !== state.rasterGeneration) return;
      const record = state.rasterTiles.get(tileId(event.coords));
      if (record?.element === event.tile) { record.loading = false; record.imageError = false; }
      if (isIndex(config.layer)) scheduleStatusPoll(200);
      renderRasterProgress(); updateMapStatus();
    });
    raster.on('tileerror', (event) => {
      if (generation !== state.rasterGeneration) return;
      const record = state.rasterTiles.get(tileId(event.coords));
      if (record?.element === event.tile) { record.loading = false; record.imageError = true; }
      if (isIndex(config.layer)) scheduleStatusPoll(250);
      renderRasterProgress(); updateMapStatus();
    });
    raster.on('tileunload', (event) => {
      if (generation !== state.rasterGeneration) return;
      const record = state.rasterTiles.get(tileId(event.coords));
      if (record?.element === event.tile) state.rasterTiles.delete(tileId(event.coords));
    });
    state.raster = raster; raster.addTo(map);
    renderRasterProgress(); updateMapStatus();
    if (isIndex()) scheduleStatusPoll(250);
  }
  function reloadRasterTile(coords) {
    const record = state.rasterTiles.get(tileId(coords));
    if (!record || !record.element.isConnected) return false;
    const key = jobKey(coords, record.config.profile, record.config.cellPixels);
    state.tileRevisions.set(key, (state.tileRevisions.get(key) || 0) + 1);
    record.loading = true; record.imageError = false;
    record.element.src = rasterUrl(record.config, coords);
    return true;
  }
  function scheduleStatusPoll(delay = POLL_MS) {
    if (!isIndex() || state.moving || document.hidden || map.getZoom() < state.minIndexZoom || state.statusController) return;
    clearTimeout(state.pollTimer);
    state.pollTimer = setTimeout(pollRasterStatus, delay);
  }
  async function pollRasterStatus() {
    state.pollTimer = null;
    if (!isIndex() || state.moving || document.hidden || state.statusController) return;
    const visible = visibleTiles(), targets = visible.filter((c) => {
      const status = state.tileStates.get(jobKey(c))?.status;
      return state.rasterTiles.has(tileId(c)) && status !== 'ready' && status !== 'error';
    });
    if (!targets.length) { renderRasterProgress(); return; }
    const generation = state.rasterGeneration, profile = state.profile, cellPixels = state.cellPixels;
    const controller = new AbortController(); state.statusController = controller;
    const batches = [];
    for (let i = 0; i < targets.length; i += STATUS_BATCH) batches.push(targets.slice(i, i + STATUS_BATCH));
    try {
      const results = await Promise.allSettled(batches.map((batch) => api('/api/raster/status?' + new URLSearchParams({ profile, cellPixels: String(cellPixels), tiles: batch.map(tileId).join(',') }), controller.signal, true)));
      if (controller.signal.aborted || generation !== state.rasterGeneration || controller !== state.statusController) return;
      const requested = new Set(targets.map(tileId)); let failed = false;
      for (const result of results) {
        if (result.status !== 'fulfilled' || !Array.isArray(result.value.tiles)) { failed = true; continue; }
        for (const entry of result.value.tiles) {
          const coords = { z: Number(entry.z), x: Number(entry.x), y: Number(entry.y) };
          if (!requested.has(tileId(coords))) continue;
          const key = jobKey(coords, profile, cellPixels), previous = state.tileStates.get(key);
          const status = ['queued','running','ready','error','queue_full'].includes(entry.status) ? entry.status : 'queued';
          const next = { ...previous, ...entry, status }; state.tileStates.set(key, next);
          if (status === 'ready' && previous?.status !== 'ready') {
            // A 202 PNG may already be displayed. Refresh only this newly completed image.
            reloadRasterTile(coords);
            const selection = state.selectedCell;
            if (selection?.pending && tileId(selection.coords) === tileId(coords) && selection.profile === profile && selection.cellPixels === cellPixels) requestCell(selection);
          } else if (status === 'queue_full' && Date.now() >= (previous?.nextRetryAt || 0)) {
            const retries = (previous?.retries || 0) + 1;
            next.retries = retries; next.nextRetryAt = Date.now() + Math.min(15000, 2500 * 2 ** Math.min(retries - 1, 3));
            // queue_full was not accepted by the server; a new PNG request retries enqueueing.
            reloadRasterTile(coords);
          }
          if (state.selectedCell?.pending && tileId(state.selectedCell.coords) === tileId(coords)) {
            if (status === 'error') showCellFailure(state.selectedCell, entry.error || 'Не удалось завершить расчёт этой области.');
            else if (status !== 'ready') renderCellPending(state.selectedCell, next);
          }
        }
      }
      state.pollError = failed ? 'Часть сведений о расчёте временно недоступна.' : '';
      pruneTileStates(); renderRasterProgress();
    } catch (error) {
      if (error.name !== 'AbortError' && generation === state.rasterGeneration) { state.pollError = 'Не удалось получить состояние расчёта. Повторяем запрос.'; renderRasterProgress(); }
    } finally {
      if (controller === state.statusController) {
        state.statusController = null;
        const pending = visibleTiles().some((c) => state.rasterTiles.has(tileId(c)) && !['ready','error'].includes(state.tileStates.get(jobKey(c))?.status));
        if (pending) scheduleStatusPoll(state.pollError ? 6000 : POLL_MS);
      }
    }
  }
  function pruneTileStates() {
    if (state.tileStates.size <= 400) return;
    const current = new Set(visibleTiles().map((c) => jobKey(c)));
    for (const key of state.tileStates.keys()) {
      if (state.tileStates.size <= 300) break;
      if (!current.has(key)) { state.tileStates.delete(key); state.tileRevisions.delete(key); }
    }
  }
  function renderRasterProgress() {
    if (!isIndex()) return;
    const visible = visibleTiles(); let ready = 0, errors = 0, full = 0, running = 0, partial = 0, done = 0, total = 0, imageErrors = 0;
    for (const coords of visible) {
      const data = state.tileStates.get(jobKey(coords)) || {}, status = data.status;
      if (status === 'ready') { ready++; partial++; }
      else if (status === 'error') errors++;
      else if (status === 'queue_full') full++;
      else if (status === 'running') { running++; if (number(data.totalSources) > 0) partial += Math.min(.98, Math.max(0, (number(data.doneSources) || 0) / data.totalSources)); }
      if (number(data.totalSources) > 0) { total += Number(data.totalSources); done += Math.min(Number(data.totalSources), Math.max(0, number(data.doneSources) || 0)); }
      if (state.rasterTiles.get(tileId(coords))?.imageError) imageErrors++;
    }
    const percent = visible.length ? Math.round(partial / visible.length * 100) : 0;
    $('#calculationBar').style.width = percent + '%'; $('#calculationProgress').setAttribute('aria-valuenow', String(percent));
    let label = 'Ожидание', text = 'Появляющиеся области рассчитываются на сервере.';
    if (map.getZoom() < state.minIndexZoom) text = 'Увеличьте карту до масштаба ' + state.minIndexZoom + '.';
    else if (document.hidden) { label = 'Пауза опроса'; text = 'Расчёт на сервере продолжается. Сведения обновятся при возвращении к карте.'; }
    else if (state.moving) { label = 'Перемещение'; text = 'После остановки карты проверим только видимые области.'; }
    else if (visible.length && ready === visible.length) { label = imageErrors ? 'Ошибка картинки' : 'Готово'; text = 'Готово ' + ready + ' из ' + visible.length + ' участков карты. Нажмите ячейку для подробностей.'; }
    else if (errors) { label = 'Есть ошибки'; text = 'Готово ' + ready + ' из ' + visible.length + '; не рассчитано из-за ошибки: ' + errors + '.'; }
    else if (full) { label = 'Очередь занята'; text = 'Готово ' + ready + ' из ' + visible.length + '. Для ' + full + ' участков повторяем постановку в очередь.'; }
    else if (running) { label = 'Рассчитывается'; text = 'Готово ' + ready + ' из ' + visible.length + ' участков карты; в работе: ' + running + '.'; }
    else if (visible.length) { label = 'В очереди'; text = 'Готово ' + ready + ' из ' + visible.length + '. Ожидаем расчёт остальных участков.'; }
    if (state.pollError) { label = 'Нет ответа'; text = state.pollError + ' Готово ' + ready + ' из ' + visible.length + '.'; }
    setText('#calculationState', label); $('#calculationState').className = 'calc-state ' + (ready === visible.length && visible.length && !imageErrors ? 'done' : errors || state.pollError || imageErrors ? 'error' : '');
    setText('#calculationText', text);
    setText('#calculationSources', total > 0 ? 'Исходных входов обработано: ' + count(done) + ' / ' + count(total) + '. Каждый сравнивается с остальными входами своей ячейки.' : ready === visible.length && visible.length ? 'Готовый результат; пустые ячейки могут не содержать пары входов.' : 'Нерассчитанная область не означает нулевой обход.');
    $('#retryRaster').hidden = !(errors || full || state.pollError || imageErrors);
  }
  function retryVisibleRaster() {
    cancelRasterPolling(); state.pollError = '';
    for (const coords of visibleTiles()) {
      const key = jobKey(coords), value = state.tileStates.get(key), record = state.rasterTiles.get(tileId(coords));
      if (!value || value.status === 'error' || value.status === 'queue_full' || record?.imageError) {
        state.tileStates.delete(key); reloadRasterTile(coords);
      }
    }
    if (state.selectedCell) { state.selectedCell.pending = true; requestCell(state.selectedCell); }
    renderRasterProgress(); scheduleStatusPoll(200);
  }
  // Grid addressing is derived from global EPSG:3857 pixels, not container pixels.
  function cellAtLatLng(latlng) {
    const z = Math.round(map.getZoom()), pixels = map.project(latlng, z), x = Math.floor(pixels.x / TILE_SIZE), y = Math.floor(pixels.y / TILE_SIZE);
    const column = Math.floor((pixels.x - x * TILE_SIZE) / state.cellPixels), row = Math.floor((pixels.y - y * TILE_SIZE) / state.cellPixels);
    const left = x * TILE_SIZE + column * state.cellPixels, top = y * TILE_SIZE + row * state.cellPixels;
    return { coords: { z, x, y }, column, row, bounds: L.latLngBounds(map.unproject(L.point(left, top), z), map.unproject(L.point(left + state.cellPixels, top + state.cellPixels), z)), center: map.unproject(L.point(left + state.cellPixels / 2, top + state.cellPixels / 2), z) };
  }
  function inspectCell(latlng) {
    if (!isIndex()) return;
    if (map.getZoom() < state.minIndexZoom) { toast('Увеличьте карту до масштаба ' + state.minIndexZoom + ' для расчёта ячеек.'); return; }
    if (state.moving) return;
    cancelPicking(); closeCell(); $('#featureCard').hidden = true;
    const selected = { ...cellAtLatLng(latlng), layer: state.analysisLayer, profile: state.profile, cellPixels: state.cellPixels, pending: true, loading: false };
    const limit = 2 ** selected.coords.z;
    if (selected.coords.x < 0 || selected.coords.x >= limit || selected.coords.y < 0 || selected.coords.y >= limit) return;
    state.selectedCell = selected;
    $('.map-panel').classList.add('cell-open');
    L.rectangle(selected.bounds, { pane: 'selection', interactive: false, color: '#163f35', weight: 2.2, fillColor: '#fff', fillOpacity: .08, dashArray: '5 4' }).addTo(selectionLayer);
    selected.popup = L.popup({ className: 'analysis-cell-popup', maxWidth: 360, minWidth: 270, maxHeight: 460, autoPanPadding: [22, 22], closeButton: true }).setLatLng(selected.center);
    renderCellPending(selected, {}); selected.popup.openOn(map);
    requestCell(selected);
  }
  function closeCell() {
    const selected = state.selectedCell; state.selectedCell = null;
    $('.map-panel').classList.remove('cell-open');
    state.cellController?.abort(); state.cellController = null;
    selectionLayer.clearLayers();
    if (selected?.popup && map.hasLayer(selected.popup)) map.removeLayer(selected.popup);
  }
  function cellHeading(selected) {
    const width = selected.bounds.getSouthWest().distanceTo(selected.bounds.getSouthEast());
    return '<span class="eyebrow">' + esc(profileNames[selected.profile]) + ' сценарий</span><h2>' + esc(analysisNames[selected.layer]) + '</h2><p class="cell-size">Ячейка около ' + esc(metres(width)) + ' по стороне</p>';
  }
  function setCellContent(selected, html) {
    if (state.selectedCell !== selected) return;
    const container = document.createElement('div'); container.className = 'cell-popup-body'; container.innerHTML = html;
    container.querySelector('[data-cell-retry]')?.addEventListener('click', () => {
      state.tileStates.delete(jobKey(selected.coords, selected.profile, selected.cellPixels)); reloadRasterTile(selected.coords); requestCell(selected); scheduleStatusPoll(200);
    });
    selected.popup.setContent(container);
  }
  function renderCellPending(selected, progress) {
    if (state.selectedCell !== selected || !selected.pending) return;
    const text = progress.status === 'queue_full' ? 'Очередь занята. Повторяем запрос для видимой области.' : progress.status === 'running' ? 'Рассчитываем все направленные пары входов…' : 'Ожидаем завершения расчёта…';
    const total = number(progress.totalSources), done = number(progress.doneSources);
    setCellContent(selected, cellHeading(selected) + '<div class="cell-pending" role="status"><span class="spinner"></span><span>' + esc(text) + '</span></div>' + (total > 0 ? '<p class="cell-note">Исходных входов: ' + count(done || 0) + ' / ' + count(total) + '.</p>' : '') + '<p class="cell-note">Сведения появятся автоматически. Ожидание не означает отсутствия пути.</p>');
  }
  function showCellFailure(selected, message) {
    if (state.selectedCell !== selected) return;
    selected.pending = false;
    setCellContent(selected, cellHeading(selected) + '<div class="cell-error"><strong>Расчёт недоступен</strong><p>' + esc(message) + '</p></div><button class="small-button" data-cell-retry>Проверить ещё раз</button>');
  }
  async function requestCell(selected) {
    if (state.selectedCell !== selected || selected.loading) return;
    state.cellController?.abort(); const controller = new AbortController(); state.cellController = controller; selected.loading = true;
    const params = new URLSearchParams({ layer: selected.layer, profile: selected.profile, z: String(selected.coords.z), x: String(selected.coords.x), y: String(selected.coords.y), column: String(selected.column), row: String(selected.row), cellPixels: String(selected.cellPixels) });
    try {
      const result = await api('/api/raster/cell?' + params, controller.signal, true);
      if (controller.signal.aborted || state.selectedCell !== selected) return;
      if (result.status === 'ready' && result.cell) {
        selected.pending = false; selected.data = result.cell; renderCellResult(selected, result.cell);
      } else {
        selected.pending = true;
        const key = jobKey(selected.coords, selected.profile, selected.cellPixels), prior = state.tileStates.get(key);
        state.tileStates.set(key, { ...prior, ...result, status: result.status || 'queued' });
        renderCellPending(selected, result); renderRasterProgress(); scheduleStatusPoll(200);
      }
    } catch (error) { if (error.name !== 'AbortError') showCellFailure(selected, error.message); }
    finally { selected.loading = false; if (state.cellController === controller) state.cellController = null; }
  }
  function renderCellResult(selected, cell) {
    const primary = selected.layer === 'elbow_walk' ? cell.meanDisabilityToWalk : cell.meanDisabilityToAir;
    const rows = [['Входов', cell.entrances], ['Направленных пар', cell.orderedPairs], ['Путь обычной ходьбы есть', cell.walkingReachablePairs], ['Путь выбранного профиля есть', cell.accessibleReachablePairs], ['Оба пути найдены', cell.comparablePairs], ['Обычный есть, профиль недостижим', cell.accessibilityGapPairs], ['Нет пути в обоих графах', cell.unreachableBothPairs], ['Только путь выбранного профиля', cell.accessibleOnlyPairs], ['Пары с нулевой прямой', cell.zeroAirPairs]];
    const metricPairs = selected.layer === 'elbow_walk' ? cell.disabilityToWalkPairs : cell.disabilityToAirPairs;
    const means = [['Средний путь профиля', cell.meanAccessibleM], ['Средний обычный путь', cell.meanWalkingM], ['Средняя прямая', cell.meanAirM], ['Средние лишние метры к ходьбе', cell.meanExtraM]];
    let note = 'Коэффициенты — средние по парам, для которых соответствующее отношение определено. Недостижимость учтена отдельно.';
    if ((number(cell.entrances) || 0) < 2) note = 'В этой ячейке меньше двух известных входов. Пары для сравнения отсутствуют; это не оценка доступности территории.';
    else if (number(primary) === null) note = 'Определённого коэффициента для этой ячейки нет. Счётчики показывают недостижимые пары и случаи без подходящего ориентира.';
    const gap = selected.layer === 'elbow_walk' ? number(cell.accessibilityGapPairs) || 0 : Math.max(0, (number(cell.orderedPairs) || 0) - (number(cell.accessibleReachablePairs) || 0));
    let html = cellHeading(selected) + '<div class="cell-ratios"><div' + (selected.layer === 'elbow_walk' ? ' class="primary"' : '') + '><span>К обычной ходьбе</span><strong>' + esc(ratio(cell.meanDisabilityToWalk)) + '</strong></div><div' + (selected.layer === 'elbow_air' ? ' class="primary"' : '') + '><span>К прямой</span><strong>' + esc(ratio(cell.meanDisabilityToAir)) + '</strong></div></div>';
    if (gap > 0) html += '<p class="cell-gap"><i class="hatch-swatch"></i>' + esc(selected.layer === 'elbow_walk' ? 'Обычный путь есть, путь профиля не найден: ' : 'Без пути выбранного профиля: ') + count(gap) + ' пар.</p>';
    html += '<dl class="cell-counts">' + rows.map(([label, value]) => '<dt>' + esc(label) + '</dt><dd>' + count(value) + '</dd>').join('') + '</dl>';
    if (number(metricPairs) !== null) html += '<p class="cell-note">Пар в выбранном среднем коэффициенте: ' + count(metricPairs) + '.</p>';
    html += '<details class="cell-details"><summary>Средние длины и знаменатели</summary><dl>' + means.map(([label, value]) => '<dt>' + esc(label) + '</dt><dd>' + esc(metres(value)) + '</dd>').join('') + '</dl><p>Средние длины относятся к своим наборам достижимых пар. Нулевой обычный путь и нулевая прямая исключаются из соответствующих отношений.</p></details><p class="cell-note">' + esc(note) + '</p><p class="cell-note">Все направленные пары внутри ячейки · без общественного транспорта.</p>';
    setCellContent(selected, html);
    selectionLayer.eachLayer((layer) => layer.setStyle?.({ dashArray: null }));
  }

  $$('[data-tab]').forEach((button, index, buttons) => {
    button.onclick = () => switchTab(button.dataset.tab);
    button.onkeydown = (event) => {
      if (!['ArrowLeft','ArrowRight','Home','End'].includes(event.key)) return;
      event.preventDefault();
      const next = event.key === 'Home' ? 0 : event.key === 'End' ? buttons.length - 1 : (index + (event.key === 'ArrowRight' ? 1 : -1) + buttons.length) % buttons.length;
      switchTab(buttons[next].dataset.tab); buttons[next].focus();
    };
  });
  $('#analysisProfile').onchange = (event) => setProfile(event.target.value);
  $$('[name="analysisLayer"]').forEach((input) => { input.onchange = () => { if (input.checked) setAnalysisLayer(input.value); }; });
  $('#overlayOpacity').oninput = (event) => { state.opacity = Number(event.target.value) / 100; setText('#opacityValue', event.target.value + '%'); state.raster?.setOpacity(state.opacity); };
  $('#cellPixels').onchange = (event) => {
    const pixels = Number(event.target.value); if (![32,64,128].includes(pixels)) return;
    state.cellPixels = pixels; updateAnalysisControls(); rebuildRaster();
  };
  $('#zoomToIndex').onclick = () => map.setZoom(state.minIndexZoom);
  $('#retryRaster').onclick = retryVisibleRaster;
  $('#inspectCenter').onclick = () => inspectCell(map.getCenter());
  $$('[data-layer]').forEach((input) => { input.onchange = () => { if (input.checked) state.enabled.add(input.dataset.layer); else state.enabled.delete(input.dataset.layer); fetchLayer(input.dataset.layer); }; });
  $('#fitCity').onclick = () => { if (state.cityBounds) map.fitBounds(state.cityBounds, { padding: [35,35], maxZoom: 12 }); else map.setView([55.794,49.112], 12); };
  $('#refreshData').onclick = async () => {
    const button = $('#refreshData'); if (button.disabled) return; button.disabled = true; button.classList.add('loading');
    cancelRasterPolling(); state.tileStates.clear(); state.tileRevisions.clear();
    try { await Promise.allSettled([loadSummary(), loadRasterSummary()]); base.redraw(); rebuildRaster(); refreshLayers(); }
    finally { button.disabled = false; button.classList.remove('loading'); }
  };
  $('#closeFeature').onclick = () => { $('#featureCard').hidden = true; };
  $('#pickFrom').onclick = () => { closeCell(); startPicking('from'); }; $('#pickTo').onclick = () => { closeCell(); startPicking('to'); };
  $('#entrancePicker').ontoggle = () => { if ($('#entrancePicker').open) enableEntrances(true); };
  $('#entranceSearch').oninput = renderEntranceList;
  $('#entranceSelect').onchange = () => { $('#listFrom').disabled = !$('#entranceSelect').value; $('#listTo').disabled = !$('#entranceSelect').value; };
  for (const [id, which] of [['listFrom','from'],['listTo','to']]) $('#' + id).onclick = () => { const feature = state.entranceFeatures.find((f) => entranceId(f) === $('#entranceSelect').value); if (feature) chooseEndpoint(which, feature); };
  $('#cancelPick').onclick = cancelPicking; $('#buildRoute').onclick = buildRoute; $('#clearRoute').onclick = clearRoute;
  $('#swapRoute').onclick = () => { [state.from, state.to] = [state.to, state.from]; renderEndpoints(); if (state.from && state.to) buildRoute(); };
  $('#routeProfile').onchange = () => { $('#routeProfileNote').textContent = profileNotes[$('#routeProfile').value]; if (state.from && state.to) buildRoute(); };
  $('#routeTransit').onchange = () => { if (state.from && state.to) buildRoute(); };
  $('#legendToggle').onclick = () => { const expanded = $('#legendToggle').getAttribute('aria-expanded') !== 'true'; $('#legendToggle').setAttribute('aria-expanded', String(expanded)); $('#legendBody').hidden = !expanded; };
  $('#openSidebar').onclick = () => { $('#sidebar').classList.add('is-open'); $('#closeSidebar').focus(); };
  $('#closeSidebar').onclick = () => { $('#sidebar').classList.remove('is-open'); $('#openSidebar').focus(); };
  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') { cancelPicking(); closeCell(); $('#featureCard').hidden = true; $('#sidebar').classList.remove('is-open'); }
  });
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) cancelRasterPolling(); else scheduleStatusPoll(100);
    renderRasterProgress();
  });
  map.on('dragstart', () => { state.interacted = true; });
  map.on('movestart', () => { state.moving = true; cancelRasterPolling(); renderRasterProgress(); });
  map.on('zoomstart', closeCell);
  map.on('moveend', () => {
    state.moving = false; clearTimeout(vectorTimer); vectorTimer = setTimeout(refreshLayers, 180);
    updateAnalysisControls(); updateMapStatus(); scheduleStatusPoll(200);
  });
  map.on('resize', () => { updateCellSizePreview(); scheduleStatusPoll(250); });
  map.on('click', (event) => {
    state.interacted = true;
    if (state.picking) { toast('Нажмите кружок входа. Произвольная точка не заменяет входную группу.'); return; }
    $('#featureCard').hidden = true;
    if (map.hasLayer(repairs) && repairData) {
      const hit=repairData.points.find(p=>map.latLngToContainerPoint([p.lat,p.lon]).distanceTo(event.containerPoint)<=(p.rank<=10?14:p.rank<=50?10:8));
      if(hit){showRepair(hit,false);return;}
    }
    if (isIndex()) inspectCell(event.latlng);
  });
  map.on('popupclose', (event) => { if (state.selectedCell?.popup === event.popup) closeCell(); });
  $('#routeProfileNote').textContent = profileNotes[state.profile];
  if (window.innerWidth <= 760) { $('#legendToggle').setAttribute('aria-expanded', 'false'); $('#legendBody').hidden = true; }
  base.addTo(map); rebuildRaster(); updateAnalysisControls(); renderNetworkSummary(); renderEntranceList();
  loadSummary(); loadRasterSummary(); loadCityBoundary();
})();
