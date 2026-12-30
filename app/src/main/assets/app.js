'use strict';
/* Pro Player: toda la lógica de la pantalla. Lo que suena lo lleva Android (Player.java). */
const A = window.Android, $ = s => document.querySelector(s);
const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const J = (s, d) => { try { return JSON.parse(s) || d; } catch (e) { return d; } };
const store = { get: (k, d) => { try { return J(localStorage.getItem('pp.' + k), d); } catch (e) { return d; } }, set: (k, v) => { try { localStorage.setItem('pp.' + k, JSON.stringify(v)); } catch (e) { } } };
const clock = ms => { ms = Math.max(0, ms || 0); const s = Math.floor(ms / 1000), h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60; return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(s % 60).padStart(2, '0'); };
const size = b => !b ? '' : b > 1e9 ? (b / 1e9).toFixed(1).replace('.', ',') + ' GB' : Math.max(1, Math.round(b / 1e6)) + ' MB';
const plain = s => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();

const IC = {
  video: '<rect x="2" y="5" width="20" height="14" rx="3"/><path class="f" d="M10 9v6l5-3z"/>', music: '<circle cx="7" cy="18" r="3"/><circle cx="18" cy="16" r="3"/><path d="M10 18V5l11-2v13"/>',
  folder: '<path d="M3 7a2 2 0 0 1 2-2h4l2 3h8a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>', gear: '<circle cx="12" cy="12" r="3.2"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2.1 2.1M16.9 16.9 19 19M5 19l2.1-2.1M16.9 7.1 19 5"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>', sort: '<path d="M4 7h16M7 12h10M10 17h4"/>', back: '<path d="M15 5l-7 7 7 7"/>', down: '<path d="M5 9l7 7 7-7"/>', x: '<path d="M6 6l12 12M18 6 6 18"/>',
  play: '<path class="f" d="M7 4v16l13-8z"/>', pause: '<path class="f" d="M6 4h4v16H6zM14 4h4v16h-4z"/>', next: '<path class="f" d="M5 5v14l10-7z"/><path d="M18 5v14"/>', prev: '<path class="f" d="M19 5v14L9 12z"/><path d="M6 5v14"/>',
  back10: '<path d="M4 4v5h5M4.6 9A8.5 8.5 0 1 1 3.5 13"/>', fwd10: '<path d="M20 4v5h-5M19.4 9A8.5 8.5 0 1 0 20.5 13"/>', shuffle: '<path d="M3 7h4l10 10h4M3 17h4l3-3M14 10l3-3h4M18 4l3 3-3 3M18 14l3 3-3 3"/>', repeat: '<path d="M17 2l4 4-4 4M3 11V9a3 3 0 0 1 3-3h15M7 22l-4-4 4-4M21 13v2a3 3 0 0 1-3 3H3"/>',
  heart: '<path d="M12 20S3 14.500 3 8.500A4.500 4.500 0 0 1 12 7a4.500 4.500 0 0 1 9 1.500C21 14.500 12 20 12 20z"/>', heartOn: '<path class="f" d="M12 20S3 14.500 3 8.500A4.500 4.500 0 0 1 12 7a4.500 4.500 0 0 1 9 1.500C21 14.500 12 20 12 20z"/>',
  list: '<path d="M4 6h16M4 12h16M4 18h9"/>', cc: '<rect x="2" y="5" width="20" height="14" rx="3"/><path d="M6 14h5M14 14h4M6 10.500h3"/>', more: '<circle class="f" cx="5" cy="12" r="2"/><circle class="f" cx="12" cy="12" r="2"/><circle class="f" cx="19" cy="12" r="2"/>',
  fit: '<path d="M4 9V5h5M20 9V5h-5M4 15v4h5M20 15v4h-5"/>', lock: '<rect x="5" y="11" width="14" height="9" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/>', rotate: '<rect x="8" y="3" width="8" height="13" rx="2"/><path d="M4 14a8 8 0 0 0 8 7M9 19l3 2-2 2.500"/>',
  pip: '<rect x="2" y="4" width="20" height="16" rx="3"/><rect class="f" x="12" y="11" width="7" height="6" rx="1"/>', ear: '<path d="M4 15v-3a8 8 0 0 1 16 0v3"/><rect x="3" y="14" width="4" height="6" rx="1.500"/><rect x="17" y="14" width="4" height="6" rx="1.500"/>',
  link: '<path d="M10 14a4 4 0 0 0 6 .5l3-3a4 4 0 0 0-6-6l-1 1M14 10a4 4 0 0 0-6-.5l-3 3a4 4 0 0 0 6 6l1-1"/>', open: '<path d="M12 16V4M7 9l5-5 5 5M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3"/>', disc: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="2.500"/>', user: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>', usb: '<rect x="7" y="9" width="10" height="12" rx="2"/><path d="M9 9V3h6v6"/>', speed: '<path d="M4 18a9 9 0 1 1 16 0M12 14l4-5"/>', moon: '<path d="M20 14A8.500 8.500 0 1 1 10 4a7 7 0 0 0 10 10z"/>', eq: '<path d="M6 4v8M6 16v4M12 4v3M12 11v9M18 4v10M18 18v2M4 14h4M10 9h4M16 16h4"/>', info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 7.500v.1"/>', check: '<path d="M5 12l5 5 9-10"/>', minus: '<path d="M5 12h14"/>', plus: '<path d="M5 12h14M12 5v14"/>'
};
const ic = n => '<svg viewBox="0 0 24 24">' + IC[n] + '</svg>';
const ib = (n, act, label, cls, extra) => '<button class="ib ' + (cls || '') + '" data-act="' + act + '" aria-label="' + label + '">' + ic(n) + (extra || '') + '</button>';

/* Los mismos 8 temas que Pro Radio */
const THEMES = {
  neon: { n: 'Neón', a1: '#3ee7ff', a2: '#b04dff', bg: '#0c0f2e', g1: '#2b2273', g2: '#3a1561', panel: '#1a1d4a' },
  hielo: { n: 'Azul hielo', a1: '#6cc4ff', a2: '#4d6bff', bg: '#08101f', g1: '#12305e', g2: '#1a2160', panel: '#14213f' },
  bosque: { n: 'Esmeralda', a1: '#5cffb0', a2: '#17b4d8', bg: '#06151a', g1: '#0d3a35', g2: '#0b2a45', panel: '#10302f' },
  sunset: { n: 'Atardecer', a1: '#ffb347', a2: '#ff4f8b', bg: '#150b1c', g1: '#4a1b3d', g2: '#5a2a12', panel: '#2c1530' },
  rojo: { n: 'Deportivo', a1: '#ff5a4d', a2: '#ff9a3c', bg: '#110a0b', g1: '#3d1015', g2: '#2e1a0b', panel: '#2a1517' },
  oro: { n: 'Oro', a1: '#ffd36b', a2: '#ff9100', bg: '#110f09', g1: '#3a2f12', g2: '#2c1b08', panel: '#29230f' },
  rosa: { n: 'Rosa', a1: '#ff7ad9', a2: '#9b5cff', bg: '#140a1a', g1: '#4a1749', g2: '#2a1460', panel: '#2a1336' },
  grafito: { n: 'Grafito', a1: '#e6e9f5', a2: '#8a93b8', bg: '#0d0e12', g1: '#272a33', g2: '#1c1e26', panel: '#1f222b' }
};
let theme = store.get('theme', 'neon'), fx = store.get('fx', 'ondas');
if (!THEMES[theme]) theme = 'neon';
const rgb = h => { const n = parseInt(h.slice(1), 16); return [n >> 16, n >> 8 & 255, n & 255].join(','); };
function paint() {
  const t = THEMES[theme], st = document.documentElement.style;
  ['a1', 'a2', 'bg', 'g1', 'g2', 'panel'].forEach(k => st.setProperty('--' + k, t[k]));
  st.setProperty('--a1rgb', rgb(t.a1)); st.setProperty('--a2rgb', rgb(t.a2));
  ['none', 'ondas', 'aura', 'barras'].forEach(k => document.body.classList.toggle('fx-' + k, k === fx));
}
paint();
function hora() { const d = new Date(); $('#clock').textContent = String(d.getHours()).padStart(2, '0') + ':' + String(d.getMinutes()).padStart(2, '0'); }
hora(); setInterval(hora, 5000);

/* ===================== estado ===================== */
let S = { i: -1, n: 0, pos: 0, len: 0, rate: 1 }, Q = [], acc = J(A.access(), {}), lib = null, favs = store.get('favs', {});
let tab = store.get('tab', 'videos'), search = null, vFolder = '', mMode = 'songs', mGroup = null, path = [], cur = null, roots = null;
let sortBy = store.get('sort', 'date'), listNow = [], open = false, audioOnly = false, locked = false, uiT = 0, dragging = false, lastVideo = null, oriented = '';
let scaleN = 0, sheetName = '', audDelay = 0, subDelay = 0, tracks = null, presets = null, prefs = J(A.prefs(), {}), shown = 0;

const SCALES = [['SURFACE_BEST_FIT', 'Ajustar'], ['SURFACE_FIT_SCREEN', 'Llenar (recorta)'], ['SURFACE_FILL', 'Estirar'], ['SURFACE_16_9', '16:9'], ['SURFACE_4_3', '4:3'], ['SURFACE_ORIGINAL', 'Tamaño original']];
const TABS = [['videos', 'video', 'Vídeos'], ['music', 'music', 'Música'], ['folders', 'folder', 'Carpetas'], ['settings', 'gear', 'Ajustes']];

/* ===================== listas ===================== */
const thumb = (it, sq) => '<img loading="lazy" onerror="this.remove()" src="https://pp.local/t?k=' + it.k + '&u=' + encodeURIComponent(it.u) + '" alt="">';
const local = it => it.u[0] === '/' || it.u.indexOf('content:') === 0;
const slim = l => JSON.stringify(l.map(x => ({ u: x.u, t: x.t, s: x.s || '', k: x.k, d: x.d || 0 })));

function draw() {
  $('#tabs').innerHTML = TABS.map(t => '<button data-tab="' + t[0] + '" class="' + (tab === t[0] ? 'on' : '') + '">' + ic(t[1]) + t[2] + '</button>').join('');
  document.body.classList.toggle('cfg', tab === 'settings');
  ({ videos: drawVideos, music: drawMusic, folders: drawFolders, settings: drawSettings })[tab]();
  $('#view').scrollTop = 0;
}

function head(title, o) {
  o = o || {};
  let h = o.back ? ib('back', 'up', 'Atrás') + '<h1 class="el">' + esc(title) + '</h1>' : o.search ? '<div class="chips">' + (o.chips || '') + '</div>' : '';
  if (h) h = '<div class="h1">' + h + (o.btns || '') + '</div>';
  if (search !== null && o.search) h += '<input id="q" placeholder="Buscar" value="' + esc(search) + '">';
  $('#head').innerHTML = h;
  const q = $('#q');
  if (q) q.oninput = () => { search = q.value; (tab === 'videos' ? listVideos : listMusic)(); };
}
const found = l => { const q = plain(search).trim(); return q ? l.filter(x => plain(x.t + ' ' + (x.s || '') + ' ' + (x.al || '')).indexOf(q) >= 0) : l; };

function askAccess() {
  return '<div class="empty">' + ic(tab === 'music' ? 'music' : 'video') + '<h2>Deja que Pro Player vea tus archivos</h2><p>Solo los lee para mostrarlos aquí. No salen de tu aparato.</p><button class="btn" data-act="askRead">Dar permiso</button><button class="btn g" data-act="pick">Elegir archivos a mano</button></div>';
}
const none = (t, p) => '<div class="empty">' + ic(tab === 'music' ? 'music' : 'folder') + '<h2>' + t + '</h2><p>' + p + '</p><button class="btn g" data-act="pick">Elegir archivos</button></div>';

function fill(html, l, one, wrap) {                 // pinta de 80 en 80: con miles de canciones no se atasca
  listNow = l; shown = 0;
  $('#view').innerHTML = html + '<div id="items" class="' + (wrap || '') + '"></div>';
  fill.one = one; more();
}
function more() {
  const box = $('#items'); if (!box || shown >= listNow.length) return;
  const part = listNow.slice(shown, shown + 80);
  box.insertAdjacentHTML('beforeend', part.map((x, i) => fill.one(x, shown + i)).join(''));
  shown += part.length;
}
$('#view').addEventListener('scroll', e => { const v = e.target; if (v.scrollTop + v.clientHeight > v.scrollHeight - 900) more(); }, { passive: true });

const vCard = (x, i, at) => {
  const p = resumes[x.u];
  return '<button class="card" data-' + (at || 'i') + '="' + i + '"><div class="th">' + ic(x.k === 'a' ? 'music' : 'video') + (local(x) ? thumb(x) : '') + (x.d ? '<span class="tm">' + clock(x.d) + '</span>' : '') + (p && x.d ? '<span class="pg" style="width:' + Math.min(100, p.p / x.d * 100) + '%"></span>' : '') + '</div><b>' + esc(x.t) + '</b><i class="el">' + esc([x.h ? Math.min(x.w, x.h) + 'p' : '', size(x.z)].filter(Boolean).join(' · ') || x.s) + '</i></button>';
};
const row = (x, i) => '<div role="button" class="row li ' + (S.u === x.u ? 'on' : '') + '" data-i="' + i + '" data-u="' + esc(x.u) + '"><span class="num">' + (i + 1) + '</span><span class="ic">' + ic(x.k === 'v' ? 'video' : x.k === 'a' ? 'music' : 'list') + (local(x) && x.k !== 'u' ? thumb(x) : '') + '</span><span class="tx"><b class="el">' + esc(x.t) + '</b><i class="el">' + esc([x.s, x.al || size(x.z)].filter(Boolean).join(' · ')) + '</i></span><span class="vz"><u></u><u></u><u></u></span>' + (x.d ? '<span class="rt">' + clock(x.d) + '</span>' : '') + (x.k === 'a' ? '<button class="hb ' + (favs[x.u] ? 'on' : '') + '" data-fv="' + i + '" aria-label="Favorita">' + ic(favs[x.u] ? 'heartOn' : 'heart') + '</button>' : '') + '</div>';

let resumes = {}, going = [];
function drawVideos() {
  resumes = J(A.resume(), {});
  const fs = lib ? [...new Set(lib.videos.map(v => v.s))].filter(Boolean).sort((a, b) => a.localeCompare(b)) : [];
  if (vFolder && fs.indexOf(vFolder) < 0) vFolder = '';
  head('Vídeos', { search: 1, btns: ib('search', 'search', 'Buscar', search !== null ? 'on' : '') + ib('sort', 'sort', 'Ordenar'), chips: fs.length > 1 ? ['', ...fs].map(f => '<button class="chip ' + (f === vFolder ? 'on' : '') + '" data-vf="' + esc(f) + '">' + (esc(f) || 'Todos') + '</button>').join('') : '' });
  listVideos();
}
function listVideos() {
  if (!acc.read) { $('#view').innerHTML = askAccess(); return; }
  if (!lib) { $('#view').innerHTML = '<div class="empty"><p>Buscando tus vídeos…</p></div>'; return; }
  let l = found(lib.videos.filter(v => !vFolder || v.s === vFolder));
  const by = { date: (a, b) => b.m - a.m, name: (a, b) => a.t.localeCompare(b.t, 'es', { numeric: true }), long: (a, b) => b.d - a.d, big: (a, b) => b.z - a.z };
  l = l.slice().sort(by[sortBy]);
  going = !search && !vFolder ? Object.values(resumes).sort((a, b) => b.w - a.w).slice(0, 12) : [];
  if (!l.length && !going.length) { $('#view').innerHTML = search ? '<div class="empty"><p>Nada con «' + esc(search) + '».</p></div>' : none('No hay vídeos', 'Si los tienes en un USB, búscalos en Carpetas.'); return; }
  fill((going.length ? '<div class="sec">Seguir viendo</div><div class="strip">' + going.map((x, i) => vCard(x, i, 'go')).join('') + '</div><div class="sec">Todos</div>' : ''), l, (x, i) => vCard(x, i), 'grid');
}

function drawMusic() {
  if (mGroup) head(mGroup.name, { back: 1, btns: ib('shuffle', 'playShuffle', 'Aleatorio') + ib('play', 'playAll', 'Reproducir todo') });
  else head('Música', { search: 1, btns: ib('search', 'search', 'Buscar', search !== null ? 'on' : '') + ib('shuffle', 'playShuffle', 'Aleatorio'),
    chips: [['songs', 'Canciones'], ['al', 'Álbumes'], ['s', 'Artistas'], ['favs', 'Favoritas']].map(c => '<button class="chip ' + (mMode === c[0] ? 'on' : '') + '" data-mm="' + c[0] + '">' + c[1] + '</button>').join('') });
  listMusic();
}
function listMusic() {
  if (!acc.read) { $('#view').innerHTML = askAccess(); return; }
  if (!lib) { $('#view').innerHTML = '<div class="empty"><p>Buscando tu música…</p></div>'; return; }
  if (mGroup) { fill('', mGroup.list, row); return; }
  const l = found(mMode === 'favs' ? Object.values(favs) : lib.audios);
  if (!l.length) { $('#view').innerHTML = search ? '<div class="empty"><p>Nada con «' + esc(search) + '».</p></div>' : mMode === 'favs' ? '<div class="empty">' + ic('heart') + '<h2>Aún no hay favoritas</h2><p>Toca el corazón mientras suena una canción.</p></div>' : none('No hay música', 'Si la tienes en un USB, búscala en Carpetas.'); return; }
  if (mMode === 'songs' || mMode === 'favs') { fill('', l, row); return; }
  const g = {};
  l.forEach(x => { const n = x[mMode] || (mMode === 'al' ? 'Sin álbum' : 'Artista desconocido'); (g[n] = g[n] || []).push(x); });
  const gs = Object.keys(g).sort((a, b) => a.localeCompare(b)).map(n => ({ name: n, list: mMode === 'al' ? g[n].sort((a, b) => a.n - b.n) : g[n] }));
  fill('', gs, (x, i) => '<button class="card" data-g="' + i + '"><div class="th sq">' + ic(mMode === 'al' ? 'disc' : 'user') + (local(x.list[0]) ? thumb(x.list[0]) : '') + '</div><b>' + esc(x.name) + '</b><i class="el">' + (mMode === 'al' && x.list[0].s ? esc(x.list[0].s) + ' · ' : '') + x.list.length + (x.list.length === 1 ? ' canción' : ' canciones') + '</i></button>', 'grid');
}

function drawFolders() {
  if (path.length) {
    const f = path[path.length - 1];
    head(f.n, { back: 1, btns: ib('play', 'playAll', 'Reproducir todo') });
    if (!cur || cur.p !== f.p) { $('#view').innerHTML = '<div class="empty"><p>Abriendo…</p></div>'; A.list(f.p); return; }
    const dirs = cur.dirs.map((d, i) => '<button class="row li" data-dir="' + i + '"><span class="ic">' + ic('folder') + '</span><span class="tx"><b class="el">' + esc(d.n) + '</b></span></button>').join('');
    if (cur.denied) { $('#view').innerHTML = '<div class="empty">' + ic('lock') + '<h2>Android no deja abrir esta carpeta</h2><p>Puedes elegir los archivos a mano: funciona siempre.</p><button class="btn" data-act="pick">Elegir archivos</button></div>'; return; }
    if (!cur.dirs.length && !cur.files.length) { $('#view').innerHTML = none('Carpeta sin vídeos ni música', 'Aquí solo salen los archivos que se pueden reproducir.'); return; }
    fill(dirs, cur.files, row); return;
  }
  head('Carpetas');
  listNow = [];
  let h = '<button class="row li" data-act="pick"><span class="ic">' + ic('open') + '</span><span class="tx"><b>Elegir archivos…</b><i>Memoria, USB, Google Drive</i></span></button>'
    + '<button class="row li" data-act="url"><span class="ic">' + ic('link') + '</span><span class="tx"><b>Abrir un enlace…</b><i>Vídeo o emisora de internet, listas .m3u</i></span></button><div class="sec">En este aparato</div>';
  if (!acc.all) h += '<div class="set" style="padding:16px"><p style="margin-bottom:12px">Para ver todas las carpetas y los USB, Android pide un permiso aparte: «Acceso a todos los archivos».</p><button class="btn" data-act="askAll">Activarlo</button></div>';
  else if (roots) h += roots.map((r, i) => '<button class="row li" data-root="' + i + '"><span class="ic">' + ic(i ? 'usb' : 'folder') + '</span><span class="tx"><b class="el">' + esc(r.n) + '</b><i class="el">' + esc(r.p) + '</i></span></button>').join('') + (roots.length === 1 ? '<p style="color:var(--m);padding:12px 0">Conecta un USB y vuelve a entrar en Carpetas para verlo aquí.</p>' : '');
  $('#view').innerHTML = h;
  if (acc.all) A.roots();
}

/* ===================== ajustes ===================== */
const seg = (name, now, ops) => '<span class="seg">' + ops.map(o => '<button data-seg="' + name + '" data-v="' + o[0] + '" class="' + (String(now) === String(o[0]) ? 'on' : '') + '">' + o[1] + '</button>').join('') + '</span>';
const sline = (t, s, c) => '<div class="row"><span class="tx"><b>' + t + '</b>' + (s ? '<i>' + s + '</i>' : '') + '</span>' + c + '</div>';
function drawSettings() {
  head('Ajustes');
  $('#view').innerHTML = '<div class="grp"><div class="sec">Vídeo</div><div class="set">'
    + sline('Al salir con un vídeo puesto', '', seg('leave', prefs.leave, (acc.pip ? [['pip', 'Ventanita']] : []).concat([['audio', 'Seguir sonando'], ['pause', 'Pausar']])))
    + sline('Tamaño de los subtítulos', '', seg('subSize', prefs.subSize, [[20, 'Pequeño'], [16, 'Normal'], [12, 'Grande'], [9, 'Enorme']]))
    + sline('Usar el chip de vídeo', 'Apágalo solo si un vídeo se ve con rayas o en verde', '<button class="sw ' + (prefs.hw ? 'on' : '') + '" data-act="hw" aria-label="Usar el chip de vídeo"></button>')
    + '</div></div><div class="grp"><div class="sec">Sonido</div><div class="set">'
    + sline('Ecualizador', '', '<button class="btn g" data-act="eq">Abrir</button>')
    + sline('Subir el volumen por encima del máximo', 'Para vídeos que suenan muy bajo. Puede distorsionar', seg('boost', prefs.boost, [[100, 'No'], [130, '130 %'], [160, '160 %'], [200, '200 %']]))
    + '</div></div><div class="grp"><div class="sec">Aspecto</div><div class="set">'
    + sline('Tema de colores', THEMES[theme].n, '<span class="dots">' + Object.keys(THEMES).map(k => '<button data-theme="' + k + '" class="' + (k === theme ? 'on' : '') + '" style="background:linear-gradient(135deg,' + THEMES[k].a1 + ' 45%,' + THEMES[k].a2 + ' 55%) border-box" aria-label="' + THEMES[k].n + '"></button>').join('') + '</span>')
    + sline('Efecto al reproducir', '', seg('fx', fx, [['none', 'No'], ['ondas', 'Ondas'], ['aura', 'Aura'], ['barras', 'Barras']]))
    + '</div></div><div class="grp"><div class="sec">Aplicación</div><div class="set">'
    + sline('Pro Player ' + esc(prefs.version), 'Usa el motor libre de VLC (libVLC, licencia LGPL)', '<button class="btn g" data-act="upd">Buscar actualización</button>')
    + sline('Buscar archivos nuevos', '', '<button class="btn g" data-act="reload">Actualizar listas</button>') + '</div></div>';
}

/* ===================== reproductor ===================== */
function openPlayer() { open = true; audioOnly = false; $('#player').hidden = false; hideSheet(); drawPlayer(); showUi(); }
function closePlayer() { open = false; locked = false; $('#player').hidden = true; hideSheet(); A.bright(-1); orient('free'); syncVideo(); if (tab === 'videos') drawVideos(); drawMini(); }
function orient(o) { if (o !== oriented) { oriented = o; A.orient(o); } }
const isVideo = () => open && !!S.v && !audioOnly;
function syncVideo() {
  const v = isVideo();
  $('#app').hidden = open;
  if (v !== lastVideo) { lastVideo = v; A.video(v); if (v) A.scale(SCALES[scaleN][0]); }
}

function drawPlayer() {
  if (!open) return;
  const v = isVideo(), P = $('#player');
  P.className = (v ? 'v' : 'a') + (P.classList.contains('hideui') && v ? ' hideui' : '');
  $('#top').innerHTML = ib('down', 'close', 'Volver') + '<div class="tx">' + (v ? '<b class="el">' + esc(S.t) + '</b><i class="el">' + esc(S.s) + '</i>' : '') + '</div>'
    + (S.v && audioOnly ? '<button class="btn" data-act="seeVideo">' + ic('video') + 'Ver vídeo</button>' : '') + (v ? ib('cc', 'tracks', 'Audio y subtítulos') : '') + ib('list', 'queue', 'Lista') + ib('more', 'more', 'Más');
  $('#mid').innerHTML = '<button class="big" data-act="prev" aria-label="Anterior">' + ic('prev') + '</button><button class="big" data-act="b10" aria-label="10 segundos atrás">' + ic('back10') + '<em>10</em></button><button class="pl" data-act="toggle" aria-label="Reproducir o pausar">' + ic(S.playing ? 'pause' : 'play') + '</button><button class="big" data-act="f10" aria-label="10 segundos adelante">' + ic('fwd10') + '<em>10</em></button><button class="big" data-act="next" aria-label="Siguiente">' + ic('next') + '</button>';
  $('#bot').innerHTML = TL + '<div class="tools">'
    + (v ? ib('lock', 'lock', 'Bloquear pantalla') + ib('ear', 'onlyAudio', 'Solo audio') + ib('fit', 'scale', 'Formato de imagen') + ib('speed', 'speed', 'Velocidad', S.rate !== 1 ? 'on' : '', badge(S.rate !== 1 && S.rate + '×')) + ib('rotate', 'rotate', 'Girar') + (acc.pip ? ib('pip', 'pip', 'Ventanita') : '')
      : audioTools(1)) + '</div>';
  if (!v) $('#aud').innerHTML = art() + '<div class="tx"><span class="tag">' + tagText() + '</span><div class="st">' + esc(S.t) + '</div><div class="pr el">' + esc(S.s) + '</div>' + VIZ + '</div>';
  ranges(); tick(); syncVideo();
}
const badge = t => t ? '<em>' + t + '</em>' : '';
const audioTools = heart => ib('shuffle', 'shuffle', 'Aleatorio', S.shuffle ? 'on' : '') + ib('repeat', 'repeat', 'Repetir', S.repeat ? 'on' : '', badge(S.repeat === 2 && '1')) + (heart ? ib(favs[S.u] ? 'heartOn' : 'heart', 'fav', 'Favorita', 'heart ' + (favs[S.u] ? 'on' : '')) : '') + ib('eq', 'eq', 'Ecualizador') + ib('speed', 'speed', 'Velocidad', S.rate !== 1 ? 'on' : '', badge(S.rate !== 1 && S.rate + '×')) + ib('moon', 'sleep', 'Apagado automático', S.sleep ? 'on' : '');
const VIZ = '<div class="viz">' + Array.from({ length: 24 }, (_, i) => '<u style="animation-duration:' + (.6 + (i * 37 % 11) / 14) + 's;animation-delay:-' + (i * 53 % 17) / 10 + 's"></u>').join('') + '</div>';
const art = () => '<div class="artw"><s></s><u></u><u></u><u></u><div class="th">' + ic(S.v ? 'video' : 'music') + (S.u && local(S) ? thumb({ u: S.u, k: S.v ? 'v' : 'a' }) : '') + '</div></div>';
const tagText = () => S.i < 0 ? 'LISTO' : S.playing ? 'SONANDO' : 'EN PAUSA';
const TL = '<div class="tl"><span class="t0"></span><input type="range" class="sbar" min="0" max="1000" aria-label="Posición"><span class="t1"></span></div>';
function ranges() {
  dragging = false;
  document.querySelectorAll('.sbar').forEach(b => {
    b.oninput = () => { dragging = true; const t = b.value / 1000 * S.len; b.previousSibling.textContent = clock(t); b.style.setProperty('--v', b.value / 10 + '%'); if (open) showUi(); };
    b.onchange = () => { dragging = false; if (S.len) A.seek(b.value / 1000 * S.len); };
  });
}
/* tarjeta del reproductor a la izquierda, como en Pro Radio (pantalla en horizontal) */
function drawSide() {
  const no = S.i < 0;
  $('#side').innerHTML = '<div class="ptop"><button data-act="' + (no ? 'none' : 'open') + '" aria-label="Ampliar">' + art() + '</button><div class="tx"><span class="tag">' + tagText() + '</span><div class="st">' + esc(no ? 'Elige qué poner' : S.t) + '</div><div class="pr el">' + esc(no ? 'Toca algo de la lista' : S.s) + '</div></div></div>'
    + VIZ + TL + '<div class="ctrl"><button class="cb" data-act="prev" aria-label="Anterior">' + ic('prev') + '</button><button class="pl" data-act="toggle" aria-label="Reproducir o pausar">' + ic(S.playing ? 'pause' : 'play') + '</button><button class="cb" data-act="next" aria-label="Siguiente">' + ic('next') + '</button>'
    + (S.v ? '<button class="cb" data-act="open" aria-label="Ver vídeo">' + ic('fit') + '</button>' : '<button class="hrt" data-act="fav" aria-label="Favorita">' + ic(favs[S.u] ? 'heartOn' : 'heart') + '</button>') + '</div><div class="tools">' + audioTools(0) + ib('list', 'queue', 'Lista') + '</div>';
}
function tick() {
  const k = S.len > 0 ? S.pos / S.len * 1000 : 0;
  if (!dragging) document.querySelectorAll('.sbar').forEach(b => {
    b.previousSibling.textContent = clock(S.pos);
    b.nextSibling.textContent = S.len > 0 ? clock(S.len) : S.playing && !S.buf && S.u && S.u[0] !== '/' ? 'En directo' : '--:--';
    b.value = k; b.disabled = !(S.len > 0); b.style.setProperty('--v', k / 10 + '%');
  });
  const m = $('#mini .bar'); if (m) m.style.width = k / 10 + '%';
  $('#spin').hidden = !(open && S.buf && S.playing);
}
function drawMini() {
  drawSide(); ranges();
  const m = $('#mini'); m.hidden = S.i < 0;
  if (S.i < 0) { m.innerHTML = ''; tick(); return; }
  m.innerHTML = '<span class="bar"></span><button class="row" data-act="open"><span class="ic">' + ic(S.v ? 'video' : 'music') + (local(S) ? thumb({ u: S.u, k: S.v ? 'v' : 'a' }) : '') + '</span><span class="tx"><b class="el">' + esc(S.t) + '</b><i class="el">' + esc(S.s) + '</i></span></button>' + ib('prev', 'prev', 'Anterior') + '<button class="pl" data-act="toggle" aria-label="Reproducir o pausar">' + ic(S.playing ? 'pause' : 'play') + '</button>' + ib('next', 'next', 'Siguiente') + ib('x', 'stop', 'Cerrar');
  tick();
}
function showUi() { clearTimeout(uiT); if (locked) return; $('#player').classList.remove('hideui'); uiT = setTimeout(() => { if (isVideo() && S.playing && !sheetName && !dragging) $('#player').classList.add('hideui'); }, 3800); }
let hudT = 0;
function hud(t) { const h = $('#hud'); h.textContent = t; h.hidden = false; clearTimeout(hudT); hudT = setTimeout(() => { h.hidden = true; }, 900); }
let toastT = 0;
function toast(t) { const e = $('#toast'); e.textContent = t; e.hidden = false; clearTimeout(toastT); toastT = setTimeout(() => { e.hidden = true; }, 5000); }
function lock(b) { locked = b; clearTimeout(uiT); $('#player').classList.toggle('hideui', b); $('#unlock').innerHTML = 'Toca aquí para desbloquear'; $('#unlock').hidden = !b; if (b) setTimeout(() => { if (locked) $('#unlock').hidden = true; }, 2500); else showUi(); }

/* gestos: toque = mostrar botones, doble toque = 10 s, deslizar = avanzar, volumen (derecha) o brillo (izquierda) */
let g = null, lastTap = 0, tapT = 0, bright = store.get('bright', 0.6);
const T = $('#touch');
T.onpointerdown = e => { const v = (A.vol() || '0,15').split(',').map(Number); g = { x: e.clientX, y: e.clientY, m: '', vol: v[0], max: v[1], br: bright, pos: S.pos }; try { T.setPointerCapture(e.pointerId); } catch (x) { } };
T.onpointermove = e => {
  if (!g || locked) return;
  const dx = e.clientX - g.x, dy = g.y - e.clientY, W = innerWidth, H = innerHeight;
  if (!g.m && Math.hypot(dx, dy) > 18) g.m = Math.abs(dx) > Math.abs(dy) ? (S.len > 0 ? 'seek' : 'no') : g.y < H * .08 || g.y > H * .94 ? 'no' : g.x > W / 2 ? 'vol' : 'br';
  if (g.m === 'seek') { g.to = Math.max(0, Math.min(S.len, g.pos + dx / W * Math.min(S.len, 300000))); hud(clock(g.to) + ' (' + (g.to >= g.pos ? '+' : '−') + clock(Math.abs(g.to - g.pos)) + ')'); }
  if (g.m === 'vol') { const n = Math.max(0, Math.min(g.max, Math.round(g.vol + dy / (H * .7) * g.max))); if (n !== g.last) { g.last = n; A.setVol(n); } hud('Volumen ' + Math.round(n / g.max * 100) + ' %'); }
  if (g.m === 'br') { bright = Math.max(.02, Math.min(1, g.br + dy / (H * .7))); A.bright(bright); hud('Brillo ' + Math.round(bright * 100) + ' %'); }
};
T.onpointerup = e => {
  if (!g) return; const k = g; g = null;
  if (locked) { $('#unlock').hidden = false; clearTimeout(uiT); uiT = setTimeout(() => { $('#unlock').hidden = true; }, 2500); return; }
  if (k.m === 'seek') { A.seek(k.to); return; }
  if (k.m === 'br') store.set('bright', bright);
  if (k.m) return;
  const now = Date.now(), side = e.clientX < innerWidth * .35 ? -1 : e.clientX > innerWidth * .65 ? 1 : 0;
  if (now - lastTap < 300) { clearTimeout(tapT); lastTap = side ? now : 0; if (side) jump(side * 10000); else A.toggle(); return; }
  lastTap = now;
  tapT = setTimeout(() => { if ($('#player').classList.contains('hideui')) showUi(); else { clearTimeout(uiT); $('#player').classList.add('hideui'); } }, 300);
};
T.onpointercancel = () => { g = null; };
function jump(ms) { S.pos = Math.max(0, S.pos + ms); A.seek(S.pos); hud((ms > 0 ? '+' : '−') + '10 s'); tick(); }

/* ===================== paneles ===================== */
function sheet(name, h) { sheetName = name; $('#sheet').innerHTML = h; $('#sheet').hidden = $('#shade').hidden = false; }
function hideSheet() { sheetName = ''; $('#sheet').hidden = $('#shade').hidden = true; if (open) showUi(); }
$('#shade').onclick = hideSheet;
const pickRow = (on, attr, t) => '<button class="row ' + (on ? 'on' : '') + '" ' + attr + '><span class="tx"><b>' + t + '</b></span>' + (on ? ic('check') : '') + '</button>';
const step = (name, ms) => '<span class="stp">' + ib('minus', name + '-', 'Menos') + '<span>' + (ms > 0 ? '+' : '') + (ms / 1000).toFixed(1).replace('.', ',') + ' s</span>' + ib('plus', name + '+', 'Más') + '</span>';

const SH = {
  sort: () => sheet('sort', '<h3>Ordenar vídeos</h3>' + [['date', 'Más recientes'], ['name', 'Nombre'], ['long', 'Más largos'], ['big', 'Más pesados']].map(o => pickRow(sortBy === o[0], 'data-sort="' + o[0] + '"', o[1])).join('')),
  scale: () => sheet('scale', '<h3>Formato de imagen</h3>' + SCALES.map((o, i) => pickRow(scaleN === i, 'data-scale="' + i + '"', o[1])).join('')),
  speed: () => sheet('speed', '<h3>Velocidad</h3><div class="wrap">' + [.5, .75, 1, 1.25, 1.5, 1.75, 2, 3].map(r => '<button class="chip ' + (S.rate === r ? 'on' : '') + '" data-rate="' + r + '">' + String(r).replace('.', ',') + '×</button>').join('') + '</div>'),
  sleep: () => sheet('sleep', '<h3>Apagado automático</h3>' + (S.sleep ? '<p>' + (S.sleep < 0 ? 'Se para al terminar este archivo.' : 'Se para en ' + S.sleep + ' min.') + '</p>' : '') + [[15, '15 minutos'], [30, '30 minutos'], [45, '45 minutos'], [60, '1 hora'], [-1, 'Al terminar este archivo'], [0, 'No apagar']].map(o => pickRow(o[0] === 0 ? !S.sleep : o[0] === -1 && S.sleep < 0, 'data-sleep="' + o[0] + '"', o[1])).join('')),
  url: () => { sheet('url', '<h3>Abrir un enlace</h3><p>Dirección de un vídeo, una emisora o una lista (http, https, rtsp, .m3u, .m3u8).</p><input class="tin" id="url" type="url" placeholder="https://…" value="' + esc(store.get('url', '')) + '"><button class="btn" data-act="goUrl">Reproducir</button>'); $('#url').focus(); },
  queue: () => { sheet('queue', '<h3>Lista (' + Q.length + ')</h3>' + Q.map((x, i) => i < S.i - 30 || i > S.i + 120 ? '' : '<div class="row ' + (i === S.i ? 'on' : '') + '" data-q="' + i + '"><span class="tx"><b class="el">' + esc(x.t) + '</b><i class="el">' + esc(x.s) + '</i></span>' + (i === S.i ? ic('play') : '<button class="ib" data-rm="' + i + '" aria-label="Quitar">' + ic('x') + '</button>') + '</div>').join('')); const o = $('#sheet .on'); if (o) o.scrollIntoView({ block: 'center' }); },
  more: () => { const v = isVideo(); sheet('more', '<h3>Más</h3>' + [v && ['sleep', 'moon', 'Apagado automático'], v && ['eq', 'eq', 'Ecualizador'], v && ['repeat', 'repeat', 'Repetir: ' + ['no', 'toda la lista', 'este archivo'][S.repeat || 0]], ['tracks', 'cc', 'Audio y subtítulos'], ['info', 'info', 'Datos del archivo'], ['stop', 'x', 'Parar y cerrar']].filter(Boolean).map(o => '<button class="row" data-act="' + o[0] + '"><span class="ic">' + ic(o[1]) + '</span><span class="tx"><b>' + o[2] + '</b></span></button>').join('')); },
  tracks: () => {
    const t = tracks || { audio: [], subs: [] };
    sheet('tracks', '<h3>Audio</h3>' + (t.audio.length ? t.audio.map(x => pickRow(t.audioCur === x.id, 'data-at="' + x.id + '"', esc(x.n))).join('') : '<p>Este archivo no tiene pistas de audio.</p>')
      + '<div class="row"><span class="tx"><b>Retraso del audio</b></span>' + step('ad', audDelay) + '</div><h3 style="margin-top:20px">Subtítulos</h3>'
      + pickRow(t.subCur === -1 || !t.subs.length, 'data-st="-1"', 'Sin subtítulos') + t.subs.map(x => pickRow(t.subCur === x.id, 'data-st="' + x.id + '"', esc(x.n))).join('')
      + '<button class="row" data-act="pickSub"><span class="tx"><b>Cargar un archivo de subtítulos…</b><i>.srt, .ass, .sub, .vtt</i></span>' + ic('open') + '</button><div class="row"><span class="tx"><b>Retraso de los subtítulos</b></span>' + step('sd', subDelay) + '</div>');
  },
  info: () => sheet('info', '<h3>Datos del archivo</h3><p style="overflow-wrap:anywhere">' + esc(S.u) + '</p>' + ((tracks || {}).detail || []).map(x => '<div class="row"><span class="tx">' + esc(x) + '</span></div>').join('')),
  eq: () => {
    const e = eqNow();
    sheet('eq', '<h3>Ecualizador</h3><div class="row"><span class="tx"><b>' + (e.on ? 'Encendido' : 'Apagado') + '</b></span><button class="sw ' + (e.on ? 'on' : '') + '" data-act="eqOn" aria-label="Encender ecualizador"></button></div>'
      + (presets ? '<div class="wrap">' + presets.map((p, i) => '<button class="chip ' + (e.on && e.name === p.n ? 'on' : '') + '" data-pre="' + i + '">' + esc(EQN[p.n] || p.n) + '</button>').join('') + '</div>' : '<p>Cargando…</p>')
      + '<div class="eq">' + e.bands.map((b, i) => '<label><div><input type="range" min="-20" max="20" step="0.5" value="' + b + '" data-band="' + i + '" style="--v:' + (b + 20) * 2.5 + '%"></div>' + ['31', '63', '125', '250', '500', '1k', '2k', '4k', '8k', '16k'][i] + '</label>').join('') + '</div>');
  }
};
const EQN = { Flat: 'Plano', Classical: 'Clásica', Club: 'Club', Dance: 'Dance', 'Full bass': 'Más graves', 'Full bass and treble': 'Graves y agudos', 'Full treble': 'Más agudos', Headphones: 'Auriculares', 'Large Hall': 'Sala grande', Live: 'Directo', Party: 'Fiesta', Pop: 'Pop', Reggae: 'Reggae', Rock: 'Rock', Ska: 'Ska', Soft: 'Suave', 'Soft rock': 'Rock suave', Techno: 'Techno' };
const eqNow = () => Object.assign({ on: false, name: '', pre: 6, bands: Array(10).fill(0) }, J(A.eq(), {}));
const eqSet = (e, redraw) => { A.setEq(JSON.stringify(e)); if (redraw) SH.eq(); };
$('#sheet').addEventListener('input', e => { const b = e.target.dataset.band; if (b === undefined) return; const q = eqNow(); q.bands[+b] = +e.target.value; q.on = true; q.name = ''; e.target.style.setProperty('--v', (q.bands[+b] + 20) * 2.5 + '%'); eqSet(q); });
$('#sheet').addEventListener('change', e => { if (e.target.dataset.band !== undefined) SH.eq(); });

/* ===================== acciones ===================== */
function playList(l, i, from) { if (!l.length) return; A.play(slim(l), i, from === undefined ? -1 : from); if (l[i].k !== 'a' || innerHeight > innerWidth) openPlayer(); }
const ACT = {
  askRead: () => A.askRead(), askAll: () => A.askAll(), pick: () => A.pick(), url: SH.url, sort: SH.sort,
  search: () => { search = search === null ? '' : null; draw(); const q = $('#q'); if (q) q.focus(); },
  up: () => back(), open: openPlayer, close: closePlayer, stop: () => { A.stop(); if (open) closePlayer(); else hideSheet(); },
  playAll: () => playList(listNow, 0), playShuffle: () => { const l = mGroup || mMode === 'songs' || mMode === 'favs' ? listNow : lib ? lib.audios : []; if (!l.length) return; A.shuffle(true); playList(l, Math.floor(Math.random() * l.length)); },
  toggle: () => A.toggle(), next: () => A.next(), prev: () => A.prev(), b10: () => jump(-10000), f10: () => jump(10000),
  shuffle: () => { A.shuffle(!S.shuffle); toast(S.shuffle ? 'En orden' : 'Aleatorio'); }, repeat: () => { const r = ((S.repeat || 0) + 1) % 3; A.repeat(r); toast(['Sin repetir', 'Repetir toda la lista', 'Repetir este archivo'][r]); if (sheetName) hideSheet(); },
  fav: () => { if (!S.u) return; if (favs[S.u]) delete favs[S.u]; else favs[S.u] = { u: S.u, t: S.t, s: S.s, k: S.k, d: S.len }; store.set('favs', favs); refresh(); }, none: () => { },
  lock: () => lock(true), onlyAudio: () => { audioOnly = true; orient('free'); drawPlayer(); }, seeVideo: () => { audioOnly = false; drawPlayer(); showUi(); },
  scale: SH.scale, speed: SH.speed, sleep: SH.sleep, queue: SH.queue, more: SH.more, eq: () => { SH.eq(); if (!presets) A.eqPresets(); },
  tracks: () => { SH.tracks(); A.info(); }, info: () => { tracks = null; SH.info(); A.info(); }, pickSub: () => { hideSheet(); A.pickSub(); },
  rotate: () => orient(innerWidth > innerHeight ? 'port' : 'land'), pip: () => A.pip(),
  'ad-': () => dly('ad', -100), 'ad+': () => dly('ad', 100), 'sd-': () => dly('sd', -100), 'sd+': () => dly('sd', 100),
  goUrl: () => { const u = $('#url').value.trim(); if (!/^[a-z]+:\/\/\S+$/i.test(u)) { toast('Escribe la dirección completa, con https:// delante'); return; } store.set('url', u); playList([{ u, t: decodeURIComponentSafe(u.split(/[?#]/)[0].split('/').filter(Boolean).pop() || u), s: 'Internet', k: 'u' }], 0); },
  hw: () => { prefs.hw = !prefs.hw; A.setHw(prefs.hw); drawSettings(); }, eqOn: () => { const e = eqNow(); e.on = !e.on; eqSet(e, true); },
  upd: () => A.checkUpdate(true), reload: () => { toast('Actualizando…'); reload(); }, doUpd: () => { $('#sheet').innerHTML = '<h3>Descargando…</h3><p>Puede tardar unos minutos. Al terminar, Android te pedirá «Instalar».</p>'; A.doUpdate(); }, noUpd: hideSheet
};
const refresh = () => { if (open) drawPlayer(); else drawMini(); };
function decodeURIComponentSafe(s) { try { return decodeURIComponent(s); } catch (e) { return s; } }
function dly(k, d) { if (k === 'ad') { audDelay += d; A.audioDelay(audDelay); } else { subDelay += d; A.subDelay(subDelay); } SH.tracks(); }

document.addEventListener('click', e => {
  const b = e.target.closest('button,[data-q],[data-i]'); if (!b) return;
  const d = b.dataset;
  if (open && !locked) showUi();
  if (d.act) { ACT[d.act](); return; }
  if (d.tab) { tab = d.tab; store.set('tab', tab); search = null; mGroup = null; path = []; draw(); }
  else if (d.fv !== undefined) { const x = listNow[+d.fv]; if (favs[x.u]) delete favs[x.u]; else favs[x.u] = { u: x.u, t: x.t, s: x.s, k: x.k, d: x.d }; store.set('favs', favs); b.classList.toggle('on', !!favs[x.u]); b.innerHTML = ic(favs[x.u] ? 'heartOn' : 'heart'); refresh(); }
  else if (d.i !== undefined) playList(listNow, +d.i);
  else if (d.go !== undefined) playList([going[+d.go]], 0);
  else if (d.vf !== undefined) { vFolder = d.vf; drawVideos(); $('#view').scrollTop = 0; }
  else if (d.mm) { mMode = d.mm; drawMusic(); $('#view').scrollTop = 0; }
  else if (d.g !== undefined) { mGroup = listNow[+d.g]; draw(); }
  else if (d.root !== undefined) { path = [roots[+d.root]]; cur = null; draw(); }
  else if (d.dir !== undefined) { path.push(cur.dirs[+d.dir]); draw(); }
  else if (d.rm !== undefined) { A.removeAt(+d.rm); }
  else if (d.q !== undefined) { A.jump(+d.q); hideSheet(); }
  else if (d.sort) { sortBy = d.sort; store.set('sort', sortBy); hideSheet(); listVideos(); }
  else if (d.scale !== undefined) { scaleN = +d.scale; A.scale(SCALES[scaleN][0]); hideSheet(); hud(SCALES[scaleN][1]); }
  else if (d.rate) { A.rate(+d.rate); hideSheet(); }
  else if (d.sleep !== undefined) { A.sleep(+d.sleep); hideSheet(); toast(+d.sleep ? 'Apagado automático puesto' : 'Apagado automático quitado'); }
  else if (d.at !== undefined) { A.audioTrack(+d.at); tracks.audioCur = +d.at; SH.tracks(); }
  else if (d.st !== undefined) { A.subTrack(+d.st); if (tracks) tracks.subCur = +d.st; SH.tracks(); }
  else if (d.pre !== undefined) { const p = presets[+d.pre]; eqSet({ on: true, name: p.n, pre: p.pre, bands: p.bands }, true); }
  else if (d.theme) { theme = d.theme; store.set('theme', theme); paint(); drawSettings(); }
  else if (d.seg === 'fx') { fx = d.v; store.set('fx', fx); paint(); drawSettings(); }
  else if (d.seg) { const v = d.seg === 'leave' ? d.v : +d.v; prefs[d.seg] = v; ({ leave: 'setLeave', subSize: 'setSubSize', boost: 'boost' }[d.seg] && A[{ leave: 'setLeave', subSize: 'setSubSize', boost: 'boost' }[d.seg]](v)); drawSettings(); }
});
$('#unlock').onclick = () => lock(false);

function back() {
  if (sheetName) { hideSheet(); return true; }
  if (locked) { $('#unlock').hidden = false; return true; }
  if (open) { closePlayer(); return true; }
  if (search !== null) { search = null; draw(); return true; }
  if (mGroup) { mGroup = null; draw(); return true; }
  if (path.length) { path.pop(); draw(); return true; }
  return false;
}
function reload() { acc = J(A.access(), {}); if (acc.read) A.library(); draw(); }

/* ===================== avisos de Android ===================== */
window.PP = {
  state(s) {
    const o = S; S = s;
    if (o.u !== s.u) { audDelay = subDelay = 0; tracks = null; audioOnly = audioOnly && open; document.querySelectorAll('#items .row').forEach(r => r.classList.toggle('on', r.dataset.u === s.u)); if (open) orient('free'); }
    if (s.i < 0 && open) { closePlayer(); return; }
    if (isVideo() && s.vw && (s.vw !== o.vw || s.vh !== o.vh)) orient(s.vw >= s.vh ? 'land' : 'port');
    const same = ['u', 't', 's', 'v', 'playing', 'rate', 'repeat', 'shuffle', 'i'].every(k => o[k] === s[k]) && !o.sleep === !s.sleep;
    document.body.classList.toggle('playing', !!s.playing && !s.buf);
    if (!same) { if (!dragging) refresh(); if (o.playing !== s.playing && open) showUi(); }
    tick();
  },
  queue(q) { Q = q; if (sheetName === 'queue') SH.queue(); },
  library(l) { const same = lib && JSON.stringify(l) === JSON.stringify(lib); lib = l; if (same) return; if (tab === 'videos' || tab === 'music') { const y = $('#view').scrollTop; draw(); $('#view').scrollTop = y; } },
  roots(r) { if (JSON.stringify(r) === JSON.stringify(roots)) return; roots = r; if (tab === 'folders' && !path.length) drawFolders(); },
  folder(f) { cur = f; if (tab === 'folders' && path.length && path[path.length - 1].p === f.p) drawFolders(); },
  info(t) { tracks = t; audDelay = t.audioDelay || 0; subDelay = t.subDelay || 0; if (sheetName === 'tracks') SH.tracks(); if (sheetName === 'info') SH.info(); },
  eqPresets(p) { presets = p; if (sheetName === 'eq') SH.eq(); },
  error(m) { toast(m); }, showPlayer() { openPlayer(); }, reload, back,
  visible() { const a = J(A.access(), {}); if (a.read !== acc.read || a.all !== acc.all) reload(); else if (acc.read) A.library(); },
  update(v, n) { if (!open) sheet('upd', '<h3>Hay una versión nueva (' + esc(v) + ')</h3><p style="white-space:pre-line;margin-bottom:16px">' + esc(n) + '</p><div class="wrap"><button class="btn" data-act="doUpd">Actualizar</button><button class="btn g" data-act="noUpd">Ahora no</button></div>'); },
  updateDone() { if (sheetName === 'upd') hideSheet(); }
};
addEventListener('resize', () => { if (open) drawPlayer(); });
draw(); drawMini();
if (acc.read) A.library();
A.checkUpdate(false);
