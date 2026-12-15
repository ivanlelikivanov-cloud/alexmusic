const HOSTS = [
  "https://de1.api.radio-browser.info",
  "https://de2.api.radio-browser.info",
  "https://nl1.api.radio-browser.info",
];

const YV_PROXY = "http://localhost:8485";

const BUILTIN = [
  { id: "europa", name: "Европа Плюс", place: "Россия · поп", url: "https://ep256.hostingradio.ru:8052/europaplus256.mp3" },
  { id: "record", name: "Радио Рекорд", place: "Россия · dance", url: "https://radiorecord.hostingradio.ru/rr_main96.aacp" },
  { id: "record-deep", name: "Record Deep", place: "Россия · deep house", url: "https://radiorecord.hostingradio.ru/deep96.aacp" },
  { id: "record-chill", name: "Record Chill-Out", place: "Россия · чиллаут", url: "https://radiorecord.hostingradio.ru/chil96.aacp" },
  { id: "record-rus", name: "Record Russian Mix", place: "Россия · русские хиты", url: "https://radiorecord.hostingradio.ru/rus96.aacp" },
  { id: "record-techno", name: "Record Techno", place: "Россия · techno", url: "https://radiorecord.hostingradio.ru/techno96.aacp" },
  { id: "record-gold", name: "Record Gold", place: "Россия · хиты", url: "https://radiorecord.hostingradio.ru/gold96.aacp" },
  { id: "record-trap", name: "Record Trap", place: "Россия · trap", url: "https://radiorecord.hostingradio.ru/trap96.aacp" },
  { id: "nashe", name: "Наше радио", place: "Россия · рок", url: "https://nashe1.hostingradio.ru/nashe-128.mp3" },
  { id: "dorognoe", name: "Дорожное радио", place: "Россия · шансон", url: "http://dorognoe.hostingradio.ru:8000/radio" },
  { id: "rp", name: "Radio Paradise", place: "США · эклектика", url: "https://stream.radioparadise.com/aac-320" },
  { id: "rp-mellow", name: "Radio Paradise Mellow", place: "США · чиллаут", url: "https://stream.radioparadise.com/mellow-320" },
  { id: "rp-rock", name: "Radio Paradise Rock", place: "США · рок", url: "https://stream.radioparadise.com/rock-320" },
  { id: "groove", name: "SomaFM Groove Salad", place: "США · ambient", url: "https://ice5.somafm.com/groovesalad-128-mp3" },
  { id: "drone", name: "SomaFM Drone Zone", place: "США · ambient", url: "https://ice5.somafm.com/dronezone-128-mp3" },
  { id: "indie", name: "SomaFM Indie Pop", place: "США · indie", url: "https://ice5.somafm.com/indiepop-128-mp3" },
  { id: "metal", name: "SomaFM Metal Detector", place: "США · metal", url: "https://ice5.somafm.com/metal-128-mp3" },
  { id: "agent", name: "SomaFM Secret Agent", place: "США · lounge", url: "https://ice5.somafm.com/secretagent-128-mp3" },
  { id: "lush", name: "SomaFM Lush", place: "США · вокал", url: "https://ice5.somafm.com/lush-128-mp3" },
  { id: "beat", name: "SomaFM Beat Blender", place: "США · house", url: "https://ice5.somafm.com/beatblender-128-mp3" },
  { id: "defcon", name: "SomaFM DEF CON", place: "США · electronic", url: "https://ice5.somafm.com/defcon-128-mp3" },
  { id: "folk", name: "SomaFM Folk Forward", place: "США · folk", url: "https://ice5.somafm.com/folkfwd-128-mp3" },
  { id: "poptron", name: "SomaFM PopTron", place: "США · electropop", url: "https://ice5.somafm.com/poptron-128-mp3" },
  { id: "fip", name: "FIP", place: "Франция · джаз и мир", url: "https://icecast.radiofrance.fr/fip-midfi.mp3" },
  { id: "kexp", name: "KEXP Seattle", place: "США · indie", url: "https://kexp-mp3-128.streamguys1.com/kexp128.mp3" },
  { id: "rsj", name: "Radio Swiss Jazz", place: "Швейцария · джаз", url: "https://stream.srg-ssr.ch/m/rsj/mp3_128" },
];

const COUNTRIES = [
  ["", "Все страны"],
  ["RU", "Россия"],
  ["US", "США"],
  ["DE", "Германия"],
  ["FR", "Франция"],
  ["GB", "Великобритания"],
  ["JP", "Япония"],
  ["BR", "Бразилия"],
  ["KR", "Корея"],
  ["IN", "Индия"],
  ["IT", "Италия"],
  ["ES", "Испания"],
  ["PL", "Польша"],
  ["TR", "Турция"],
  ["UA", "Украина"],
  ["KZ", "Казахстан"],
  ["MX", "Мексика"],
  ["SE", "Швеция"],
  ["NL", "Нидерланды"],
  ["CA", "Канада"],
  ["AU", "Австралия"],
];

const TAGS = [
  ["", "Всё"],
  ["pop", "Поп"],
  ["rock", "Рок"],
  ["jazz", "Джаз"],
  ["classical", "Классика"],
  ["electronic", "Электроника"],
  ["hip hop", "Хип-хоп"],
  ["metal", "Метал"],
  ["chillout", "Чиллаут"],
  ["dance", "Танцевальная"],
  ["folk", "Фолк"],
  ["ambient", "Эмбиент"],
  ["news", "Новости"],
];

const audio = document.getElementById("audio");
const state = {
  view: "home",
  query: "",
  library: [],
  favs: [],
  recent: [],
  homeStations: [],
  radio: { country: "", tag: "", items: [], status: "idle", error: "", seq: 0 },
  archive: { items: [], status: "idle", seq: 0 },
  search: { local: [], stations: [], docs: [], status: "idle", seq: 0 },
  yandex: { query: "", tracks: [], albums: [], artists: [], status: "idle", error: "", seq: 0 },
  vk: { query: "", tracks: [], status: "idle", error: "", seq: 0 },
  yt: { query: "", tracks: [], status: "idle", error: "", seq: 0 },
  spotify: { query: "", tracks: [], status: "idle", error: "", seq: 0 },
  collection: null,
  collectionBack: "archive",
  queue: [],
  index: -1,
  shuffle: false,
  repeat: "off",
  volume: 0.9,
  busy: false,
  seeking: false,
  token: 0,
  timer: 0,
  fails: 0,
};

function builtinTrack(s) {
  return {
    id: "builtin:" + s.id,
    source: "radio",
    builtin: true,
    stationuuid: "",
    title: s.name,
    artist: s.place,
    album: "Прямой эфир",
    art: "",
    src: s.url,
    live: true,
  };
}
const BUILTIN_TRACKS = BUILTIN.map(builtinTrack);

function esc(s) {
  return String(s ?? "").replace(/[&<>"']/g, (c) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;",
  }[c]));
}
function asText(v) {
  if (Array.isArray(v)) return v.filter(Boolean).join(", ");
  return v == null ? "" : String(v);
}
function safeUrl(u) {
  const s = String(u || "");
  if (!/^https?:\/\//i.test(s) || /[\s"'<>]/.test(s)) return "";
  return s;
}
function initials(text) {
  const parts = String(text || "").trim().split(/\s+/).slice(0, 2);
  const letters = parts.map((p) => p[0] || "").join("").toUpperCase();
  return letters || "♪";
}
function gradient(seed) {
  let h = 24;
  const s = String(seed || "music");
  for (let i = 0; i < s.length; i++) h = (h + s.charCodeAt(i) * 17) % 360;
  return `linear-gradient(145deg, hsl(${h} 52% 42%), hsl(${(h + 32) % 360} 28% 14%))`;
}
function fmt(t) {
  if (!isFinite(t)) return "0:00";
  const s = Math.floor(t % 60);
  const m = Math.floor(t / 60);
  return m + ":" + String(s).padStart(2, "0");
}
function loadJson(key, fallback) {
  try {
    const value = JSON.parse(localStorage.getItem(key) || "");
    return Array.isArray(value) ? value : fallback;
  } catch {
    return fallback;
  }
}
function toast(text) {
  const el = document.getElementById("toast");
  el.textContent = text;
  el.classList.add("show");
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => el.classList.remove("show"), 3200);
}
function current() {
  return state.queue[state.index] || null;
}
function isFav(id) {
  return state.favs.some((t) => t.id === id);
}
function saveFavs() {
  localStorage.setItem("alexmusic.favs", JSON.stringify(state.favs));
}
function favRecord(track) {
  return {
    id: track.id,
    source: track.source,
    builtin: !!track.builtin,
    stationuuid: track.stationuuid || "",
    title: track.title,
    artist: track.artist,
    album: track.album || "",
    art: track.art || "",
    src: track.source === "local" ? "" : track.src,
    live: !!track.live,
  };
}
function hydrate(track) {
  if (!track) return null;
  if (track.source === "local") return state.library.find((t) => t.id === track.id) || null;
  return track;
}
function favoriteTracks() {
  return state.favs.map(hydrate).filter(Boolean);
}
function recentTracks() {
  return state.recent.map(hydrate).filter(Boolean);
}
function shownFavorites() {
  const q = state.query.trim().toLowerCase();
  const list = favoriteTracks();
  if (!q) return list;
  return list.filter((t) => (t.title + " " + t.artist).toLowerCase().includes(q));
}
function filteredLibrary() {
  const q = state.view === "library" ? state.query.trim().toLowerCase() : "";
  if (!q) return state.library;
  return state.library.filter((t) => (t.title + " " + t.artist + " " + (t.fileName || "")).toLowerCase().includes(q));
}

function coverHtml(track, size) {
  const art = safeUrl(track.art);
  const img = art ? `<img alt="" src="${esc(art)}">` : "";
  return `<span class="cover ${size}" style="background:${gradient(track.title + track.artist)}">${img}<span>${esc(initials(track.title))}</span></span>`;
}
function stationCard(track, kind, index) {
  return `<button class="card" type="button" data-play="${kind}" data-index="${index}">
    ${coverHtml(track, "lg")}
    <span class="card-title">${esc(track.title)}</span>
    <span class="card-sub">${esc(track.artist)}</span>
  </button>`;
}
function trackRow(track, kind, index, removable) {
  return `<article class="row">
    <button class="row-main" type="button" data-play="${kind}" data-index="${index}">
      ${coverHtml(track, "sm")}
      <span class="row-text">
        <span class="row-title">${esc(track.title)}</span>
        <span class="row-sub">${esc(track.artist)}</span>
      </span>
      ${track.live ? '<span class="live">эфир</span>' : ""}
    </button>
    <button class="icon-btn heart${isFav(track.id) ? " on" : ""}" type="button" data-fav="${kind}" data-index="${index}" aria-label="В избранное">${isFav(track.id) ? "♥" : "♡"}</button>
    ${removable ? `<button class="icon-btn" type="button" data-remove="${index}" aria-label="Удалить">✕</button>` : ""}
  </article>`;
}
function docCard(doc, bucket, index) {
  const creator = asText(doc.creator) || "Internet Archive";
  const year = asText(doc.year);
  const art = "https://archive.org/services/img/" + encodeURIComponent(doc.identifier);
  return `<button class="card" type="button" data-collection="${bucket}" data-index="${index}">
    ${coverHtml({ title: asText(doc.title), artist: creator, art }, "lg")}
    <span class="card-title">${esc(asText(doc.title) || doc.identifier)}</span>
    <span class="card-sub">${esc(creator)}${year ? " · " + esc(year) : ""}</span>
  </button>`;
}

function placeholder() {
  switch (state.view) {
    case "library": return "Поиск по вашим файлам";
    case "radio": return "Название станции";
    case "archive":
    case "collection": return "Исполнитель, альбом или жанр";
    case "favorites": return "Поиск в избранном";
    case "yandex": return "Трек, альбом или исполнитель";
    case "vk": return "Трек, исполнитель или паблик";
    case "yt": return "Трек, исполнитель или клип";
    case "spotify": return "Трек, альбом или исполнитель";
    default: return "Поиск: станция, исполнитель, альбом";
  }
}
function highlightNav() {
  document.querySelectorAll(".nav-btn").forEach((btn) => {
    const id = btn.dataset.nav;
    const on = id === state.view
      || (state.view === "collection" && id === "archive")
      || (state.view === "search" && id === "home");
    btn.classList.toggle("active", on);
  });
}

function viewHtml() {
  switch (state.view) {
    case "library": return libraryView();
    case "radio": return radioView();
    case "archive": return archiveView();
    case "collection": return collectionView();
    case "favorites": return favoritesView();
    case "search": return searchView();
    case "yandex": return yandexView();
    case "vk": return vkView();
    case "yt": return ytView();
    case "spotify": return spotifyView();
    default: return homeView();
  }
}
function homeView() {
  const recent = recentTracks();
  const world = state.homeStations;
  return `<section class="hero">
    <p class="eyebrow">Одно окно</p>
    <h1>Музыка с компьютера и эфир со всего мира.</h1>
    <p class="lede">Добавьте свои файлы, включите живую станцию или найдите свободную запись. Потоки идут напрямую с серверов радиостанций и Internet Archive, отдельный VPN приложению не нужен. Закрытые коммерческие каталоги здесь не открываются: у них свои лицензии и страны.</p>
    <div class="hero-actions">
      <button class="btn primary" type="button" data-pick="files">Добавить файлы</button>
      <button class="btn ghost" type="button" data-nav="radio">Радио мира</button>
      <button class="btn ghost" type="button" data-nav="archive">Свободная музыка</button>
    </div>
  </section>
  <section class="section">
    <h2>Станции, которые играют сразу</h2>
    <div class="scroller">${BUILTIN_TRACKS.map((t, i) => stationCard(t, "builtin", i)).join("")}</div>
  </section>
  ${recent.length ? `<section class="section"><h2>Недавно слушали</h2><div class="list">${recent.map((t, i) => trackRow(t, "recent", i, false)).join("")}</div></section>` : ""}
  ${world.length ? `<section class="section"><h2>Слушают в мире</h2><div class="scroller">${world.map((t, i) => stationCard(t, "home-radio", i)).join("")}</div></section>` : ""}`;
}
function libraryView() {
  const list = filteredLibrary();
  const body = state.library.length
    ? (list.length
      ? `<div class="list">${list.map((t, i) => trackRow(t, "library", i, true)).join("")}</div>`
      : `<p class="status">Ничего не нашлось.</p>`)
    : `<p class="status">Пока пусто. Нажмите «Добавить музыку», выберите папку или перетащите файлы в окно. Подойдут MP3, FLAC, WAV, OGG, M4A, AAC и Opus.</p>`;
  return `<div class="toolbar">
    <div><h2 class="block-title">Моя музыка</h2><p class="hint">${state.library.length ? state.library.length + " файлов на этом компьютере" : "Только у вас, никуда не загружается"}</p></div>
    <div class="hero-actions">
      <button class="btn ghost" type="button" data-pick="dir">Папка</button>
      <button class="btn primary" type="button" data-pick="files">Добавить файлы</button>
    </div>
  </div>${body}`;
}
function radioView() {
  const chips = TAGS.map(([id, label]) => `<button class="chip${state.radio.tag === id ? " on" : ""}" type="button" data-tag="${esc(id)}">${esc(label)}</button>`).join("");
  const options = COUNTRIES.map(([code, name]) => `<option value="${esc(code)}"${code === state.radio.country ? " selected" : ""}>${esc(name)}</option>`).join("");
  let body = "";
  if (state.radio.status === "loading") body = `<p class="status">Ищу станции…</p>`;
  else if (state.radio.status === "error") body = `<p class="status error">${esc(state.radio.error)}</p>`;
  else if (!state.radio.items.length) body = `<p class="status">Станций по этому запросу нет. Смените страну или стиль.</p>`;
  else body = `<div class="list">${state.radio.items.map((t, i) => trackRow(t, "radio", i, false)).join("")}</div>`;
  return `<section>
    <h2>Всегда под рукой</h2>
    <p class="hint">Эти эфиры проверены и открываются напрямую.</p>
    <div class="scroller">${BUILTIN_TRACKS.map((t, i) => stationCard(t, "builtin", i)).join("")}</div>
  </section>
  <section class="section">
    <div class="toolbar">
      <div><h2 class="block-title">Каталог мира</h2><p class="hint">Открытый справочник интернет-радио. Тысячи станций, у каждой свой эфир.</p></div>
      <label class="select"><span>Страна</span><select id="country">${options}</select></label>
    </div>
    <div class="chips">${chips}</div>
    <div class="section">${body}</div>
  </section>`;
}
function archiveView() {
  let body = "";
  if (state.archive.status === "loading") body = `<p class="status">Открываю Internet Archive…</p>`;
  else if (state.archive.status === "error") body = `<p class="status error">Каталог свободной музыки сейчас недоступен. Радио и ваши файлы продолжают работать.</p>`;
  else if (!state.archive.items.length) body = `<p class="status">Ничего не нашлось. Попробуйте другое имя или жанр.</p>`;
  else body = `<div class="grid">${state.archive.items.map((doc, i) => docCard(doc, "archive", i)).join("")}</div>`;
  return `<div class="toolbar">
    <div>
      <h2 class="block-title">Свободная музыка</h2>
      <p class="hint">Записи из Internet Archive: общественное достояние и свободные лицензии. Это не витрина коммерческих альбомов.</p>
    </div>
  </div>${body}`;
}
function collectionView() {
  const col = state.collection;
  if (!col) return `<p class="status">Запись не выбрана.</p>`;
  const title = asText(col.doc.title) || col.doc.identifier;
  const creator = asText(col.doc.creator) || "Internet Archive";
  let body = `<p class="status">Собираю треки…</p>`;
  if (col.status === "error") body = `<p class="status error">${esc(col.error)}</p>`;
  else if (col.status === "ready") {
    body = col.tracks.length
      ? `<div class="list">${col.tracks.map((t, i) => trackRow(t, "collection", i, false)).join("")}</div>`
      : `<p class="status">В этой записи нет файлов, которые браузер может сыграть.</p>`;
  }
  return `<div class="toolbar">
    <div>
      <button class="btn ghost" type="button" data-nav="${esc(state.collectionBack || "archive")}">Назад</button>
      <h2 class="block-title">${esc(title)}</h2>
      <p class="hint">${esc(creator)}</p>
    </div>
    ${col.tracks && col.tracks.length ? `<button class="btn primary" type="button" data-play="collection" data-index="0">Слушать всё</button>` : ""}
  </div>${body}`;
}
async function yandexFetch(path) {
  const res = await fetch(YV_PROXY + path, { headers: { Accept: "application/json" } });
  if (!res.ok) throw new Error(String(res.status));
  return res.json();
}
function yandexTrack(t) {
  return {
    id: "yandex:" + t.id,
    source: "yandex",
    title: t.title || "Трек",
    artist: t.artists || "",
    album: "",
    art: t.cover || "",
    src: t.stream_url || "",
    live: false,
  };
}
function vkTrack(t) {
  return {
    id: "vk:" + t.owner_id + ":" + t.id,
    source: "vk",
    title: t.title || "Трек",
    artist: t.artist || "",
    album: "",
    art: t.cover || "",
    src: t.url || "",
    live: false,
  };
}
function ytTrack(t) {
  return {
    id: "yt:" + t.id,
    source: "youtube",
    title: t.title || "Трек",
    artist: t.artist || "YouTube Music",
    album: t.duration || "",
    art: t.cover || "",
    src: t.stream_url || "",
    live: false,
  };
}
function spotifyTrack(t) {
  return {
    id: "spotify:" + t.id,
    source: "spotify",
    title: t.title || "Трек",
    artist: t.artist || "",
    album: t.album || "",
    art: t.cover || "",
    src: t.stream || "",
    live: false,
  };
}
async function resolveStreams(list, fetchPath, seqRef) {
  await Promise.all(list.map(async (t) => {
    try {
      const info = await yandexFetch(fetchPath + encodeURIComponent(String(t.id).replace(/^[a-z]+:/, "")));
      if (seqRef && seqRef.seq !== seqRef.value) return;
      if (info && info.url) t.src = info.url;
    } catch { /* оставляем как есть */ }
  }));
}
async function loadYandex() {
  const seq = ++state.yandex.seq;
  state.yandex.status = "loading";
  state.yandex.error = "";
  render();
  try {
    const q = state.query.trim();
    if (q) {
      const data = await yandexFetch("/yandex/search?q=" + encodeURIComponent(q) + "&limit=30");
      if (seq !== state.yandex.seq) return;
      state.yandex.tracks = (data.tracks || []).map(yandexTrack);
      state.yandex.albums = data.albums || [];
      state.yandex.artists = data.artists || [];
    } else {
      const data = await yandexFetch("/yandex/trending");
      if (seq !== state.yandex.seq) return;
      state.yandex.tracks = (data.trending || []).map(yandexTrack);
      state.yandex.albums = [];
      state.yandex.artists = [];
    }
    state.yandex.status = "ready";
  } catch {
    if (seq !== state.yandex.seq) return;
    state.yandex.tracks = [];
    state.yandex.albums = [];
    state.yandex.artists = [];
    state.yandex.status = "error";
    state.yandex.error = "Яндекс Музыка недоступна (локальный прокси не отвечает).";
  }
  if (state.view === "yandex") render();
}
async function loadVk() {
  const seq = ++state.vk.seq;
  state.vk.status = "loading";
  state.vk.error = "";
  render();
  try {
    const q = state.query.trim();
    const data = q
      ? await yandexFetch("/vk/search?q=" + encodeURIComponent(q) + "&limit=30")
      : await yandexFetch("/vk/popular");
    if (seq !== state.vk.seq) return;
    state.vk.tracks = (data.tracks || []).map(vkTrack);
    state.vk.status = "ready";
  } catch {
    if (seq !== state.vk.seq) return;
    state.vk.tracks = [];
    state.vk.status = "error";
    state.vk.error = "ВКонтакте недоступен (локальный прокси не отвечает).";
  }
  if (state.view === "vk") render();
}
async function mapLimit(items, limit, fn) {
  const queue = items.slice();
  const workers = new Array(Math.min(limit, items.length)).fill(0).map(async () => {
    while (queue.length) {
      const item = queue.shift();
      await fn(item);
    }
  });
  await Promise.all(workers);
}

async function loadYt() {
  const seq = ++state.yt.seq;
  state.yt.status = "loading";
  state.yt.error = "";
  render();
  try {
    const q = state.query.trim();
    const data = await yandexFetch("/yt/search?q=" + encodeURIComponent(q || "new music") + "&limit=30");
    if (seq !== state.yt.seq) return;
    const list = (data.tracks || []).map(ytTrack);
    state.yt.tracks = list;
    state.yt.status = "ready";
    if (state.view === "yt") render();

    // Фоновый резолв потоков: список уже виден, строки обновляются по мере готовности
    const jobs = list.filter((t) => !t.src);
    await mapLimit(jobs, 5, async (t) => {
      try {
        const info = await yandexFetch("/yt/track/" + encodeURIComponent(t.id.replace(/^yt:/, "")));
        if (seq !== state.yt.seq) return;
        if (info && info.url) {
          t.src = info.url;
          if (info.source) t.source = info.source;
          if (info.preview) t.preview = true;
          if (state.view === "yt") render();
        }
      } catch { /* оставляем как есть */ }
    });
  } catch {
    if (seq !== state.yt.seq) return;
    state.yt.tracks = [];
    state.yt.status = "error";
    state.yt.error = "YouTube Music недоступен (локальный прокси не отвечает).";
  }
  if (state.view === "yt") render();
}
async function loadSpotify() {
  const seq = ++state.spotify.seq;
  state.spotify.status = "loading";
  state.spotify.error = "";
  render();
  try {
    const q = state.query.trim();
    const data = q
      ? await yandexFetch("/spotify/search?q=" + encodeURIComponent(q) + "&limit=30")
      : await yandexFetch("/spotify/trending");
    if (seq !== state.spotify.seq) return;
    state.spotify.tracks = (data.tracks || []).map(spotifyTrack);
    state.spotify.status = "ready";
  } catch {
    if (seq !== state.spotify.seq) return;
    state.spotify.tracks = [];
    state.spotify.status = "error";
    state.spotify.error = "Spotify недоступен (локальный прокси не отвечает).";
  }
  if (state.view === "spotify") render();
}
function yandexView() {
  let body = "";
  if (state.yandex.status === "loading") body = `<p class="status">Загружаю Яндекс Музыку…</p>`;
  else if (state.yandex.status === "error") body = `<p class="status error">${esc(state.yandex.error)}</p>`;
  else if (!state.yandex.tracks.length) body = `<p class="status">Ничего не нашлось. Попробуйте другой запрос.</p>`;
  else body = `<div class="list">${state.yandex.tracks.map((t, i) => trackRow(t, "yandex", i, false)).join("")}</div>`;
  const albums = state.yandex.albums.length
    ? `<section class="section"><h2>Альбомы</h2><div class="grid">${state.yandex.albums.map((a) => `<div class="card"><span class="cover lg" style="background:${gradient(a.title || "")}">${a.cover ? `<img alt="" src="${esc(a.cover)}">` : ""}<span>${esc(initials(a.title || ""))}</span></span><span class="card-title">${esc(a.title)}</span><span class="card-sub">${esc(a.artists || "")}${a.year ? " · " + esc(a.year) : ""}</span></div>`).join("")}</div></section>`
    : "";
  const artists = state.yandex.artists.length
    ? `<section class="section"><h2>Исполнители</h2><div class="grid">${state.yandex.artists.map((a) => `<div class="card"><span class="cover lg" style="background:${gradient(a.name || "")}">${a.cover ? `<img alt="" src="${esc(a.cover)}">` : ""}<span>${esc(initials(a.name || ""))}</span></span><span class="card-title">${esc(a.name)}</span><span class="card-sub">${esc(a.genres || "")}</span></div>`).join("")}</div></section>`
    : "";
  return `<div class="toolbar">
    <div>
      <h2 class="block-title">Яндекс Музыка</h2>
      <p class="hint">Поиск, чарты и треки — без входа и подписок.</p>
    </div>
    <button class="btn ghost" type="button" data-yv="trending">Чарты</button>
  </div>${body}${albums}${artists}`;
}
function vkView() {
  let body = "";
  if (state.vk.status === "loading") body = `<p class="status">Загружаю ВКонтакте…</p>`;
  else if (state.vk.status === "error") body = `<p class="status error">${esc(state.vk.error)}</p>`;
  else if (!state.vk.tracks.length) body = `<p class="status">Ничего не нашлось. Попробуйте другой запрос.</p>`;
  else body = `<div class="list">${state.vk.tracks.map((t, i) => trackRow(t, "vk", i, false)).join("")}</div>`;
  return `<div class="toolbar">
    <div>
      <h2 class="block-title">ВКонтакте</h2>
      <p class="hint">Аудио из поиска и популярного — без входа и подписок.</p>
    </div>
    <button class="btn ghost" type="button" data-vk="popular">Популярное</button>
  </div>${body}`;
}
function ytView() {
  let body = "";
  if (state.yt.status === "loading") body = `<p class="status">Загружаю YouTube Music…</p>`;
  else if (state.yt.status === "error") body = `<p class="status error">${esc(state.yt.error)}</p>`;
  else if (!state.yt.tracks.length) body = `<p class="status">Ничего не нашлось. Попробуйте другой запрос.</p>`;
  else body = `<div class="list">${state.yt.tracks.map((t, i) => trackRow(t, "yt", i, false)).join("")}</div>`;
  return `<div class="toolbar">
    <div>
      <h2 class="block-title">YouTube Music</h2>
      <p class="hint">Поиск по YouTube Music без входа и подписок.</p>
    </div>
    <button class="btn ghost" type="button" data-yt="fresh">Свежее</button>
  </div>${body}`;
}
function spotifyView() {
  let body = "";
  if (state.spotify.status === "loading") body = `<p class="status">Загружаю Spotify…</p>`;
  else if (state.spotify.status === "error") body = `<p class="status error">${esc(state.spotify.error)}</p>`;
  else if (!state.spotify.tracks.length) body = `<p class="status">Ничего не нашлось. Попробуйте другой запрос.</p>`;
  else body = `<div class="list">${state.spotify.tracks.map((t, i) => trackRow(t, "spotify", i, false)).join("")}</div>`;
  return `<div class="toolbar">
    <div>
      <h2 class="block-title">Spotify</h2>
      <p class="hint">Чарты и поиск — без входа и подписок.</p>
    </div>
    <button class="btn ghost" type="button" data-spotify="trending">Чарты</button>
  </div>${body}`;
}
function favoritesView() {
  const list = shownFavorites();
  const body = state.favs.length
    ? (list.length ? `<div class="list">${list.map((t, i) => trackRow(t, "favorites", i, false)).join("")}</div>` : `<p class="status">Ничего не нашлось.</p>`)
    : `<p class="status">Нажмите сердце у станции или трека, и они появятся здесь.</p>`;
  return `<div class="toolbar"><h2 class="block-title">Избранное</h2></div>${body}`;
}
function searchView() {
  const q = state.query.trim();
  const ready = state.search.status === "ready";
  const local = state.search.local.map((t, i) => trackRow(t, "search-local", i, false)).join("");
  const stations = state.search.stations.map((t, i) => trackRow(t, "search-radio", i, false)).join("");
  const docs = state.search.docs.map((doc, i) => docCard(doc, "search", i)).join("");
  const wait = ready ? "" : `<p class="status">Ищу «${esc(q)}»…</p>`;
  return `<h2>Поиск: ${esc(q)}</h2>${wait}
    <section class="section"><h2>Ваши файлы</h2>${local || (ready ? `<p class="status">В библиотеке совпадений нет.</p>` : "")}</section>
    <section class="section"><h2>Радио</h2>${stations || (ready ? `<p class="status">Станции не найдены или каталог недоступен.</p>` : "")}</section>
    <section class="section"><h2>Свободные записи</h2>${docs ? `<div class="grid">${docs}</div>` : (ready ? `<p class="status">В Internet Archive совпадений нет.</p>` : "")}</section>`;
}

function render() {
  highlightNav();
  document.getElementById("q").placeholder = placeholder();
  document.getElementById("view").innerHTML = viewHtml();
  updatePlayer();
}

function listBy(kind) {
  switch (kind) {
    case "library": return filteredLibrary();
    case "builtin": return BUILTIN_TRACKS;
    case "radio": return state.radio.items;
    case "home-radio": return state.homeStations;
    case "collection": return state.collection?.tracks || [];
    case "favorites": return shownFavorites();
    case "recent": return recentTracks();
    case "search-local": return state.search.local;
    case "search-radio": return state.search.stations;
    case "queue": return state.queue;
    case "yandex": return state.yandex.tracks;
    case "vk": return state.vk.tracks;
    case "yt": return state.yt.tracks;
    case "spotify": return state.spotify.tracks;
    default: return [];
  }
}

async function radioGet(path) {
  let last;
  for (const host of HOSTS) {
    try {
      const res = await fetch(host + path, { headers: { Accept: "application/json" } });
      if (!res.ok) throw new Error(String(res.status));
      return await res.json();
    } catch (err) {
      last = err;
    }
  }
  throw last || new Error("radio");
}
function searchPath({ name = "", country = "", tag = "", limit = 40 } = {}) {
  const p = new URLSearchParams();
  p.set("limit", String(limit));
  p.set("hidebroken", "true");
  p.set("order", "votes");
  p.set("reverse", "true");
  if (name) p.set("name", name);
  if (country) p.set("countrycode", country);
  if (tag) p.set("tag", tag);
  return "/json/stations/search?" + p.toString();
}
function playableStation(s) {
  const url = String(s.url_resolved || s.url || "");
  if (!/^https?:\/\//i.test(url)) return false;
  const low = url.toLowerCase();
  if (low.includes(".m3u8") || low.includes("format=m3u8")) return false;
  if (/hls|dash|video/.test(String(s.codec || "").toLowerCase())) return false;
  return true;
}
function normalizeStation(s) {
  const tags = String(s.tags || "").split(",").map((t) => t.trim()).filter(Boolean).slice(0, 3).join(", ");
  return {
    id: "radio:" + s.stationuuid,
    source: "radio",
    builtin: false,
    stationuuid: s.stationuuid,
    title: s.name || "Станция",
    artist: [s.country, tags].filter(Boolean).join(" · ") || "Интернет-радио",
    album: [s.codec, s.bitrate ? s.bitrate + " kbps" : ""].filter(Boolean).join(" · ") || "Прямой эфир",
    art: s.favicon || "",
    src: s.url_resolved || s.url || "",
    live: true,
  };
}
async function resolveStream(track) {
  try {
    const data = await radioGet("/json/url/" + encodeURIComponent(track.stationuuid));
    const row = Array.isArray(data) ? data[0] : data;
    if (row && row.url) return row.url;
  } catch { /* оставляем адрес из каталога */ }
  return track.src;
}

function archiveSearchUrl(userQuery) {
  const clean = String(userQuery || "").replace(/[^\p{L}\p{N}\s\-'.]/gu, " ").trim();
  const q = clean
    ? `(${clean}) AND mediatype:audio AND format:MP3`
    : "mediatype:audio AND format:MP3 AND subject:music";
  const fields = ["identifier", "title", "creator", "year", "downloads"]
    .map((f) => "fl[]=" + encodeURIComponent(f))
    .join("&");
  return `https://archive.org/advancedsearch.php?q=${encodeURIComponent(q)}&${fields}&sort[]=${encodeURIComponent("downloads desc")}&rows=24&page=1&output=json`;
}
function archiveFileUrl(id, name) {
  const path = String(name).split("/").map(encodeURIComponent).join("/");
  return `https://archive.org/download/${encodeURIComponent(id)}/${path}`;
}
function pickAudio(files) {
  const all = files || [];
  const compressed = all.filter((f) => /\.(mp3|ogg|oga|m4a|aac)$/i.test(f.name || ""));
  const flac = all.filter((f) => /\.flac$/i.test(f.name || ""));
  const pool = compressed.length ? compressed : flac;
  const originals = pool.filter((f) => f.source === "original");
  const use = originals.length ? originals : pool;
  return use
    .sort((a, b) => String(a.name).localeCompare(String(b.name), "ru", { numeric: true }))
    .slice(0, 60);
}
function fileTitle(f) {
  return String(f.title || f.name || "Трек").replace(/\.[a-z0-9]{2,4}$/i, "").replace(/_/g, " ");
}

async function loadHomeStations() {
  try {
    const data = await radioGet(searchPath({ limit: 14 }));
    state.homeStations = (Array.isArray(data) ? data : []).filter(playableStation).slice(0, 12).map(normalizeStation);
  } catch {
    state.homeStations = [];
  }
  if (state.view === "home") render();
}
async function loadRadio() {
  const seq = ++state.radio.seq;
  state.radio.status = "loading";
  state.radio.error = "";
  if (state.view === "radio") render();
  try {
    const data = await radioGet(searchPath({
      name: state.query.trim(),
      country: state.radio.country,
      tag: state.radio.tag,
      limit: 48,
    }));
    if (seq !== state.radio.seq) return;
    state.radio.items = (Array.isArray(data) ? data : []).filter(playableStation).map(normalizeStation);
    state.radio.status = "ready";
  } catch {
    if (seq !== state.radio.seq) return;
    state.radio.items = [];
    state.radio.status = "error";
    state.radio.error = "Каталог станций сейчас недоступен. Встроенные эфиры выше играют напрямую, без этого каталога.";
  }
  if (state.view === "radio") render();
}
async function loadArchive() {
  const seq = ++state.archive.seq;
  state.archive.status = "loading";
  if (state.view === "archive") render();
  try {
    const res = await fetch(archiveSearchUrl(state.query.trim()));
    if (!res.ok) throw new Error(String(res.status));
    const data = await res.json();
    if (seq !== state.archive.seq) return;
    state.archive.items = (data?.response?.docs || []).filter((d) => d.identifier);
    state.archive.status = "ready";
  } catch {
    if (seq !== state.archive.seq) return;
    state.archive.items = [];
    state.archive.status = "error";
  }
  if (state.view === "archive") render();
}
async function openCollection(doc) {
  state.collectionBack = state.view === "collection" ? state.collectionBack : state.view;
  state.view = "collection";
  state.collection = { doc, tracks: [], status: "loading", error: "" };
  render();
  try {
    const res = await fetch("https://archive.org/metadata/" + encodeURIComponent(doc.identifier));
    if (!res.ok) throw new Error(String(res.status));
    const meta = await res.json();
    const creator = asText(meta.metadata?.creator) || asText(doc.creator) || "Internet Archive";
    const album = asText(meta.metadata?.title) || asText(doc.title) || doc.identifier;
    const art = "https://archive.org/services/img/" + encodeURIComponent(doc.identifier);
    const tracks = pickAudio(meta.files).map((f) => ({
      id: "ia:" + doc.identifier + ":" + f.name,
      source: "archive",
      title: fileTitle(f),
      artist: asText(f.creator) || creator,
      album,
      art,
      src: archiveFileUrl(doc.identifier, f.name),
      live: false,
    }));
    state.collection = { doc, tracks, status: "ready", error: "" };
  } catch {
    state.collection = { doc, tracks: [], status: "error", error: "Не удалось открыть запись." };
  }
  if (state.view === "collection") render();
}
async function runGlobalSearch() {
  const q = state.query.trim();
  if (q.length < 2) {
    if (state.view === "search") setView("home");
    return;
  }
  const seq = ++state.search.seq;
  state.view = "search";
  state.search.status = "loading";
  state.search.local = state.library.filter((t) => (t.title + " " + t.artist).toLowerCase().includes(q.toLowerCase()));
  state.search.stations = [];
  state.search.docs = [];
  render();
  const [stations, docs] = await Promise.all([
    radioGet(searchPath({ name: q, limit: 12 })).catch(() => []),
    fetch(archiveSearchUrl(q)).then((r) => r.json()).then((d) => d.response?.docs || []).catch(() => []),
  ]);
  if (seq !== state.search.seq || state.query.trim() !== q) return;
  state.search.stations = (Array.isArray(stations) ? stations : []).filter(playableStation).map(normalizeStation);
  state.search.docs = docs.filter((d) => d.identifier);
  state.search.status = "ready";
  if (state.view === "search") render();
}

function remember(track) {
  const rec = favRecord(track);
  state.recent = [rec, ...state.recent.filter((t) => t.id !== rec.id)].slice(0, 12);
  localStorage.setItem("alexmusic.recent", JSON.stringify(state.recent));
}
function toggleFav(track) {
  if (!track) return;
  const i = state.favs.findIndex((t) => t.id === track.id);
  if (i >= 0) state.favs.splice(i, 1);
  else state.favs.unshift(favRecord(track));
  saveFavs();
  updatePlayer();
  if (state.view === "favorites" || state.view === "home" || state.view === "library" || state.view === "radio" || state.view === "search" || state.view === "collection") render();
}
async function playAt(index) {
  if (index < 0 || index >= state.queue.length) return;
  const token = ++state.token;
  state.index = index;
  const track = state.queue[index];
  state.busy = true;
  updatePlayer();
  let src = track.src;
  if (track.source === "radio" && track.stationuuid) {
    src = await resolveStream(track);
    if (token !== state.token) return;
  }
  if (!src) {
    state.busy = false;
    toast("У этой записи нет потока");
    updatePlayer();
    return;
  }
  audio.src = src;
  try {
    await audio.play();
  } catch (err) {
    if (err && err.name === "AbortError") return;
    if (token !== state.token) return;
    state.busy = false;
    toast("Не удалось воспроизвести");
    updatePlayer();
    return;
  }
  if (token !== state.token) return;
  state.busy = false;
  remember(track);
  updatePlayer();
}
function playFrom(kind, index) {
  const list = listBy(kind).slice();
  const i = Number(index);
  if (!list[i]) return;
  state.queue = list;
  playAt(i);
}
function go(delta) {
  const n = state.queue.length;
  if (!n) return;
  if (state.shuffle && delta > 0 && n > 1) {
    let i = state.index;
    while (i === state.index) i = Math.floor(Math.random() * n);
    playAt(i);
    return;
  }
  let i = state.index + delta;
  if (i < 0) i = 0;
  if (i >= n) {
    if (state.repeat === "all") i = 0;
    else return;
  }
  playAt(i);
}
function prev() {
  const track = current();
  if (track && !track.live && audio.currentTime > 3) {
    audio.currentTime = 0;
    return;
  }
  go(-1);
}
function togglePlay() {
  if (!current()) {
    playFrom("builtin", 0);
    return;
  }
  if (audio.paused) audio.play().catch(() => toast("Браузер не разрешил звук"));
  else audio.pause();
}

function updatePlayer() {
  const track = current();
  const playing = !audio.paused && !audio.ended;
  document.body.classList.toggle("is-playing", playing);
  document.title = track ? track.title + " — АлексМьюзик" : "АлексМьюзик";
  document.getElementById("np-title").textContent = track ? track.title : "Выберите музыку";
  document.getElementById("np-artist").textContent = track ? track.artist : "Файлы, радио мира и свободные записи";
  document.getElementById("np-cover").innerHTML = coverHtml(track || { title: "АМ", artist: "" }, "sm");
  const play = document.getElementById("play");
  play.textContent = playing ? "❚❚" : "▶";
  play.classList.toggle("busy", state.busy);
  play.setAttribute("aria-label", playing ? "Пауза" : "Слушать");
  const fav = document.getElementById("fav");
  fav.disabled = !track;
  fav.classList.toggle("on", !!(track && isFav(track.id)));
  fav.textContent = track && isFav(track.id) ? "♥" : "♡";
  document.getElementById("shuffle").classList.toggle("on", state.shuffle);
  const rep = document.getElementById("repeat");
  rep.dataset.mode = state.repeat;
  rep.classList.toggle("on", state.repeat !== "off");
  rep.textContent = state.repeat === "one" ? "1" : "↻";
  rep.setAttribute("aria-label", state.repeat === "one" ? "Повтор одного" : state.repeat === "all" ? "Повтор очереди" : "Повтор выключен");
  updateProgress();
  if ("mediaSession" in navigator && track) {
    navigator.mediaSession.metadata = new MediaMetadata({
      title: track.title,
      artist: track.artist,
      album: track.album || "АлексМьюзик",
    });
  }
  updateQueue();
}
function updateProgress() {
  const track = current();
  const bar = document.getElementById("bar");
  bar.classList.toggle("live", !!(track && track.live));
  document.getElementById("dur").textContent = track && track.live ? "ЭФИР" : (isFinite(audio.duration) ? fmt(audio.duration) : "0:00");
  if (track && track.live) document.getElementById("cur").textContent = "";
  else if (!state.seeking) document.getElementById("cur").textContent = fmt(audio.currentTime || 0);
  if (!state.seeking) {
    const width = track && track.live ? "100%" : (isFinite(audio.duration) && audio.duration > 0 ? (audio.currentTime / audio.duration * 100) + "%" : "0%");
    document.getElementById("bar-fill").style.width = width;
  }
}
function updateQueue() {
  const panel = document.getElementById("queue");
  if (panel.hidden) return;
  const list = document.getElementById("queue-list");
  list.innerHTML = state.queue.length
    ? state.queue.map((t, i) => `<button type="button" class="q-item${i === state.index ? " on" : ""}" data-play="queue" data-index="${i}"><span>${esc(t.title)}</span><small>${esc(t.artist)}</small></button>`).join("")
    : `<p class="empty">Очередь пуста. Включите станцию или трек.</p>`;
}

function setView(view) {
  state.view = view;
  document.getElementById("q").placeholder = placeholder();
  if (view === "radio") return loadRadio();
  if (view === "archive") return loadArchive();
  if (view === "yandex") return loadYandex();
  if (view === "vk") return loadVk();
  if (view === "yt") return loadYt();
  if (view === "spotify") return loadSpotify();
  render();
}

function idb() {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open("alexmusic", 1);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains("tracks")) db.createObjectStore("tracks", { keyPath: "id" });
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}
function dbGetAll() {
  return idb().then((db) => new Promise((resolve, reject) => {
    const req = db.transaction("tracks", "readonly").objectStore("tracks").getAll();
    req.onsuccess = () => resolve(req.result || []);
    req.onerror = () => reject(req.error);
  }));
}
function dbPut(row) {
  return idb().then((db) => new Promise((resolve, reject) => {
    const tx = db.transaction("tracks", "readwrite");
    tx.objectStore("tracks").put(row);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  }));
}
function dbDelete(id) {
  return idb().then((db) => new Promise((resolve, reject) => {
    const tx = db.transaction("tracks", "readwrite");
    tx.objectStore("tracks").delete(id);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  }));
}
function parseName(filename) {
  const base = filename.replace(/\.[^.]+$/, "").replace(/_/g, " ").trim();
  const m = base.match(/^(.+?)\s[-–—]\s(.+)$/);
  if (m) return { artist: m[1].trim(), title: m[2].trim() };
  return { artist: "Неизвестный исполнитель", title: base || "Трек" };
}
function isAudio(file) {
  return file.type.startsWith("audio/") || /\.(mp3|flac|wav|ogg|oga|m4a|aac|opus|wma)$/i.test(file.name);
}
function localTrack(row, src) {
  return {
    id: row.id,
    source: "local",
    title: row.title,
    artist: row.artist,
    fileName: row.fileName,
    size: row.size,
    added: row.added || 0,
    album: "Моя музыка",
    art: "",
    src,
    live: false,
  };
}
async function addFiles(fileList) {
  const files = [...fileList].filter(isAudio);
  if (!files.length) {
    toast("В выборе нет звуковых файлов");
    return;
  }
  let added = 0;
  for (const file of files) {
    if (state.library.some((t) => t.fileName === file.name && t.size === file.size)) continue;
    const parsed = parseName(file.name);
    const row = {
      id: crypto.randomUUID(),
      title: parsed.title,
      artist: parsed.artist,
      fileName: file.name,
      size: file.size,
      added: Date.now(),
      blob: file,
    };
    await dbPut(row);
    state.library.unshift(localTrack(row, URL.createObjectURL(file)));
    added += 1;
  }
  toast(added ? "Добавлено файлов: " + added : "Эти файлы уже есть в библиотеке");
  if (state.view === "home" || state.view === "library" || state.view === "search") render();
}
async function removeLocal(index) {
  const track = filteredLibrary()[index];
  if (!track) return;
  await dbDelete(track.id);
  if (track.src) URL.revokeObjectURL(track.src);
  state.library = state.library.filter((t) => t.id !== track.id);
  state.favs = state.favs.filter((t) => t.id !== track.id);
  state.recent = state.recent.filter((t) => t.id !== track.id);
  saveFavs();
  localStorage.setItem("alexmusic.recent", JSON.stringify(state.recent));
  const playingId = current()?.id;
  state.queue = state.queue.filter((t) => t.id !== track.id);
  if (playingId === track.id) {
    state.token += 1;
    audio.pause();
    audio.removeAttribute("src");
    state.index = -1;
  } else {
    state.index = state.queue.findIndex((t) => t.id === playingId);
  }
  render();
  toast("Трек удалён из библиотеки");
}

function bind() {
  document.body.addEventListener("click", (e) => {
    const nav = e.target.closest("[data-nav]");
    if (nav && nav.dataset.nav) {
      setView(nav.dataset.nav);
      return;
    }
    const pick = e.target.closest("[data-pick]");
    if (pick) {
      document.getElementById(pick.dataset.pick === "dir" ? "dir-input" : "file-input").click();
      return;
    }
    const tag = e.target.closest("[data-tag]");
    if (tag && state.view === "radio") {
      state.radio.tag = tag.dataset.tag || "";
      loadRadio();
      return;
    }
    const yv = e.target.closest("[data-yv]");
    if (yv && yv.dataset.yv === "trending") {
      state.query = "";
      document.getElementById("q").value = "";
      loadYandex();
      return;
    }
    const vk = e.target.closest("[data-vk]");
    if (vk && vk.dataset.vk === "popular") {
      state.query = "";
      document.getElementById("q").value = "";
      loadVk();
      return;
    }
    const yt = e.target.closest("[data-yt]");
    if (yt && yt.dataset.yt === "fresh") {
      state.query = "";
      document.getElementById("q").value = "";
      loadYt();
      return;
    }
    const sp = e.target.closest("[data-spotify]");
    if (sp && sp.dataset.spotify === "trending") {
      state.query = "";
      document.getElementById("q").value = "";
      loadSpotify();
      return;
    }
    const col = e.target.closest("[data-collection]");
    if (col) {
      const list = col.dataset.collection === "search" ? state.search.docs : state.archive.items;
      const doc = list[Number(col.dataset.index)];
      if (doc) openCollection(doc);
      return;
    }
    const favBtn = e.target.closest("[data-fav]");
    if (favBtn) {
      const track = listBy(favBtn.dataset.fav)[Number(favBtn.dataset.index)];
      if (track) toggleFav(track);
      return;
    }
    const remove = e.target.closest("[data-remove]");
    if (remove) {
      removeLocal(Number(remove.dataset.remove));
      return;
    }
    const play = e.target.closest("[data-play]");
    if (play) playFrom(play.dataset.play, play.dataset.index);
  });

  document.body.addEventListener("change", (e) => {
    if (e.target.id === "country") {
      state.radio.country = e.target.value;
      loadRadio();
    }
  });
  document.body.addEventListener("error", (e) => {
    if (e.target.tagName === "IMG") e.target.remove();
  }, true);

  document.getElementById("q").addEventListener("input", (e) => {
    state.query = e.target.value;
    clearTimeout(state.timer);
    state.timer = setTimeout(() => {
      if (state.view === "library" || state.view === "favorites") {
        render();
        return;
      }
      if (state.view === "radio") return loadRadio();
      if (state.view === "archive" || state.view === "collection") {
        state.view = "archive";
        return loadArchive();
      }
      if (state.view === "yandex") return loadYandex();
      if (state.view === "vk") return loadVk();
      if (state.view === "yt") return loadYt();
      if (state.view === "spotify") return loadSpotify();
      runGlobalSearch();
    }, 380);
  });

  for (const id of ["file-input", "dir-input"]) {
    document.getElementById(id).addEventListener("change", (e) => {
      addFiles(e.target.files);
      e.target.value = "";
    });
  }

  document.getElementById("play").addEventListener("click", togglePlay);
  document.getElementById("prev").addEventListener("click", prev);
  document.getElementById("next").addEventListener("click", () => go(1));
  document.getElementById("shuffle").addEventListener("click", () => {
    state.shuffle = !state.shuffle;
    updatePlayer();
  });
  document.getElementById("repeat").addEventListener("click", () => {
    state.repeat = state.repeat === "off" ? "all" : state.repeat === "all" ? "one" : "off";
    updatePlayer();
  });
  document.getElementById("fav").addEventListener("click", () => toggleFav(current()));
  document.getElementById("vol").addEventListener("input", (e) => {
    state.volume = Number(e.target.value);
    audio.volume = state.volume;
    localStorage.setItem("alexmusic.volume", String(state.volume));
  });
  document.getElementById("queue-btn").addEventListener("click", () => {
    const panel = document.getElementById("queue");
    panel.hidden = !panel.hidden;
    updateQueue();
  });
  document.getElementById("queue-close").addEventListener("click", () => {
    document.getElementById("queue").hidden = true;
  });

  const bar = document.getElementById("bar");
  bar.addEventListener("pointerdown", (e) => {
    const track = current();
    if (!track || track.live || !isFinite(audio.duration) || audio.duration <= 0) return;
    state.seeking = true;
    const move = (ev) => {
      const rect = bar.getBoundingClientRect();
      const ratio = Math.min(1, Math.max(0, (ev.clientX - rect.left) / rect.width));
      state.seekRatio = ratio;
      document.getElementById("bar-fill").style.width = (ratio * 100) + "%";
      document.getElementById("cur").textContent = fmt(ratio * audio.duration);
    };
    const up = () => {
      state.seeking = false;
      if (isFinite(audio.duration)) audio.currentTime = (state.seekRatio || 0) * audio.duration;
      window.removeEventListener("pointermove", move);
      window.removeEventListener("pointerup", up);
    };
    move(e);
    window.addEventListener("pointermove", move);
    window.addEventListener("pointerup", up);
  });

  window.addEventListener("keydown", (e) => {
    const typing = /input|textarea|select/i.test(e.target.tagName);
    if (e.code === "Space" && !typing) {
      e.preventDefault();
      togglePlay();
    }
    if (typing) return;
    const track = current();
    if (!track || track.live || !isFinite(audio.duration)) return;
    if (e.code === "ArrowRight") audio.currentTime = Math.min(audio.duration, audio.currentTime + 5);
    if (e.code === "ArrowLeft") audio.currentTime = Math.max(0, audio.currentTime - 5);
  });

  let dragDepth = 0;
  document.addEventListener("dragenter", (e) => {
    if (!e.dataTransfer || ![...e.dataTransfer.types].includes("Files")) return;
    dragDepth += 1;
    document.getElementById("drop").hidden = false;
  });
  document.addEventListener("dragover", (e) => {
    if (e.dataTransfer && [...e.dataTransfer.types].includes("Files")) e.preventDefault();
  });
  document.addEventListener("dragleave", () => {
    dragDepth = Math.max(0, dragDepth - 1);
    if (!dragDepth) document.getElementById("drop").hidden = true;
  });
  document.addEventListener("drop", (e) => {
    if (!e.dataTransfer || ![...e.dataTransfer.types].includes("Files")) return;
    e.preventDefault();
    dragDepth = 0;
    document.getElementById("drop").hidden = true;
    addFiles(e.dataTransfer.files);
  });

  audio.addEventListener("play", updatePlayer);
  audio.addEventListener("pause", updatePlayer);
  audio.addEventListener("timeupdate", updateProgress);
  audio.addEventListener("playing", () => {
    state.fails = 0;
    state.busy = false;
    updatePlayer();
  });
  audio.addEventListener("ended", () => {
    if (state.repeat === "one") {
      audio.currentTime = 0;
      audio.play().catch(() => {});
      return;
    }
    if (state.shuffle || state.index + 1 < state.queue.length || state.repeat === "all") go(1);
    else updatePlayer();
  });
  audio.addEventListener("error", () => {
    if (!audio.getAttribute("src")) return;
    state.fails += 1;
    state.busy = false;
    toast("Поток недоступен");
    if (state.fails < 3 && state.queue.length > 1) go(1);
    else updatePlayer();
  });

  if ("mediaSession" in navigator) {
    try {
      navigator.mediaSession.setActionHandler("play", () => audio.play());
      navigator.mediaSession.setActionHandler("pause", () => audio.pause());
      navigator.mediaSession.setActionHandler("previoustrack", prev);
      navigator.mediaSession.setActionHandler("nexttrack", () => go(1));
    } catch { /* некоторые браузеры не принимают отдельные действия */ }
  }
}

async function init() {
  state.favs = loadJson("alexmusic.favs", []);
  state.recent = loadJson("alexmusic.recent", []);
  const storedVolume = localStorage.getItem("alexmusic.volume");
  const vol = storedVolume == null || storedVolume === "" ? NaN : Number(storedVolume);
  state.volume = Number.isFinite(vol) ? Math.min(1, Math.max(0, vol)) : 0.9;
  audio.volume = state.volume;
  document.getElementById("vol").value = String(state.volume);
  try {
    const rows = await dbGetAll();
    state.library = rows
      .filter((row) => row && row.blob)
      .map((row) => localTrack(row, URL.createObjectURL(row.blob)))
      .sort((a, b) => (b.added || 0) - (a.added || 0));
  } catch {
    toast("Не удалось открыть библиотеку браузера");
  }
  if (location.protocol === "file:") document.getElementById("file-banner").hidden = false;
  bind();
  render();
  loadHomeStations();
}

init();
