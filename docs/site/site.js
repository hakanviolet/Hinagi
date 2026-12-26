/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

import { presets, render, scheme, swatch, texture } from "./field.js";

const words = {
  en: {
    presets: ["Dawn", "Tide", "Moss", "Wisteria", "Persimmon", "Plum", "Harvest", "Lagoon", "Dusk", "Mist", "Ink"],
    textures: { none: "None", grain: "Grain", washi: "Washi", linen: "Linen" },
    spaces: ["Personal", "Work", "Islands"],
    sidebar: "Show or hide the sidebar",
    newTab: "New tab",
    close: "Close",
    openTab: "Open as a tab",
    weather: "Weather",
    calendar: "Calendar",
    draft: "Draft 3",
    radio: "Night radio: live",
    release: (version, size) => `Version ${version}, ${size} MB. Android 8.0 or newer, 64‑bit ARM.`,
    ferry: {
      name: "COAST",
      title: "The first ferry still leaves at the same hour",
      text: [
        "Most of the people waiting at [the old pier] know each other. Before opening the stall, the tea seller holds every glass up to the light; the gulls are at least as punctual.",
        "At ten past six the ropes come off. Nobody looks at a clock. The engine finds its note, and the town behind it turns into a row of lights.",
      ],
    },
    pier: {
      name: "HARBOUR",
      title: "The old pier opens again",
      text: [
        "For nine winters it stood behind a fence. Now it has new boards, the same railings and a bench that faces the wrong way, towards the town.",
        "Whoever sits there in the evening sees the windows light up one by one.",
        "The hut at the far end sells soup and fishing line. It closes when the soup is gone, which is usually before the fishing starts.",
      ],
    },
  },
  tr: {
    presets: ["Şafak", "Gelgit", "Yosun", "Mor salkım", "Trabzon hurması", "Erik", "Hasat", "Lagün", "Alacakaranlık", "Sis", "Mürekkep"],
    textures: { none: "Yok", grain: "Kum", washi: "Washi", linen: "Keten" },
    spaces: ["Kişisel", "İş", "Adalar"],
    sidebar: "Kenar çubuğunu göster veya gizle",
    newTab: "Yeni sekme",
    close: "Kapat",
    openTab: "Sekme olarak aç",
    weather: "Hava durumu",
    calendar: "Takvim",
    draft: "Taslak 3",
    radio: "Gece radyosu: canlı",
    release: (version, size) => `Sürüm ${version}, ${size} MB. Android 8.0 veya üstü, 64 bit ARM.`,
    ferry: {
      name: "KIYI",
      title: "İlk vapur hâlâ aynı saatte kalkıyor",
      text: [
        "[Eski iskelede] bekleyenlerin çoğu birbirini tanır. Çaycı tezgâhı açmadan önce her bardağı ışığa tutar; martılar da en az onun kadar dakiktir.",
        "Altıyı on geçe halatlar çözülür. Kimse saate bakmaz. Motor kendi sesini bulur, arkada kalan kasaba bir sıra ışığa dönüşür.",
      ],
    },
    pier: {
      name: "LİMAN",
      title: "Eski iskele yeniden açıldı",
      text: [
        "Dokuz kış bir çitin arkasında durdu. Şimdi yeni tahtaları, aynı korkulukları ve ters yöne, kasabaya bakan bir bankı var.",
        "Akşam orada oturan, pencerelerin birer birer yandığını görür.",
        "En uçtaki kulübede çorba ve misina satılır. Çorba bitince kapanır, bu da genellikle balık başlamadan olur.",
      ],
    },
  },
};
const t = words[document.documentElement.lang] ?? words.en;
const $ = (selector, root = document) => root.querySelector(selector);
document.documentElement.classList.add("js");

// Spaces. The one that is open colours the whole site.

const marks = {
  music: ["#d2435f", "audio"], photos: ["#2b8c80", "image"], notes: ["#dd931a", "pencil"], map: ["#3a6cd2", "place"],
  weather: ["#3d97d6", "sun"], radio: ["#6a49b6", "mic"], coast: ["#365fa1", "C"], harbour: ["#a1367f", "H"],
  calendar: ["#a14436", "C"], documents: ["#3a8f5c", "D"], blank: ["#8a8791", "plus"],
};
const tab = (site, title, page) => ({ site, title, page });
const spaces = [
  { symbol: "sun", look: { ...presets.dawn }, preset: "dawn", pinned: tab("weather", t.weather), selected: 0,
    tabs: [tab("coast", t.ferry.title, "ferry"), tab("harbour", t.pier.title, "pier"), tab("radio", t.radio)] },
  { symbol: "wrench", look: { ...presets.tide }, preset: "tide", pinned: tab("calendar", t.calendar), selected: 1,
    tabs: [tab("documents", t.draft), tab("harbour", t.pier.title, "pier")] },
  { symbol: "⛵", look: { ...presets.harvest }, preset: "harvest", selected: 0, tabs: [tab("coast", t.ferry.title, "ferry")] },
];
let active = 0;
const space = () => spaces[active];

// Colours

const night = matchMedia("(prefers-color-scheme: dark)");
const still = matchMedia("(prefers-reduced-motion: reduce)");
const FIELD = 48;
let shown;
let frame;

function paint(pixels) {
  shown = pixels;
  for (const canvas of document.querySelectorAll("canvas.field")) {
    canvas.width = canvas.height = FIELD;
    const context = canvas.getContext("2d");
    const image = context.createImageData(FIELD, FIELD);
    pixels.forEach(([r, g, b], i) => image.data.set([r, g, b, 255], i * 4));
    context.putImageData(image, 0, 0);
  }
}

function dress(isGradual = true) {
  const { look } = space();
  const root = document.documentElement.style;
  for (const [name, value] of Object.entries(scheme(look, night.matches))) root.setProperty(name, value);
  root.setProperty("--texture", texture(look));
  root.setProperty("--texture-size", `${192 / Math.max(1, devicePixelRatio)}px`);

  const from = shown;
  const to = render(look, FIELD, night.matches);
  cancelAnimationFrame(frame);
  if (!from || !isGradual || still.matches) return paint(to);
  const start = performance.now();
  const step = (now) => {
    const at = Math.min(1, Math.max(0, now - start) / 420);
    const eased = 1 - (1 - at) ** 3;
    paint(to.map((color, i) => color.map((value, c) => from[i][c] + (value - from[i][c]) * eased)));
    if (at < 1) frame = requestAnimationFrame(step);
  };
  frame = requestAnimationFrame(step);
}

// Drawings

const icons = {
  sidebar: '<rect x="3" y="4" width="18" height="16" rx="3"/><path d="M9 4v16"/>',
  back: '<path d="M20 12H4m7-7-7 7 7 7"/>',
  forward: '<path d="M4 12h16m-7-7 7 7-7 7"/>',
  reload: '<path d="M19.5 9A8 8 0 1 0 20 13M20 4v5h-5"/>',
  shield: '<path d="M12 3 5 5.5V11c0 4.5 2.8 8 7 10 4.2-2 7-5.5 7-10V5.5ZM9 11.5l2.2 2.2L15.2 9.6"/>',
  dots: '<path d="M5 12h.01M12 12h.01M19 12h.01"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  cross: '<path d="m5 5 14 14M19 5 5 19"/>',
  expand: '<path d="M14 4h6v6m0-6-7 7M10 20H4v-6m0 6 7-7"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 3v1.5M12 19.5V21M3 12h1.5M19.5 12H21M5.6 5.6l1.1 1.1M17.3 17.3l1.1 1.1M5.6 18.4l1.1-1.1M17.3 6.7l1.1-1.1"/>',
  wrench: '<path d="M9 3.5a5 5 0 0 0-.5 8.7V19a2.5 2.5 0 0 0 5 0h2v-6.8A5 5 0 0 0 15 3.5V8l-1.5 1h-3L9 8Z" transform="translate(0 .5)"/>',
  audio: '<path d="M4 10v4M8 7v10M12 4v16M16 7v10M20 10v4"/>',
  image: '<rect x="3" y="4" width="18" height="16" rx="3"/><path d="m4 17 5-5 4 4 3-3 4 4"/>',
  pencil: '<path d="M15 5l4 4L9 19l-5 1 1-5Z"/>',
  place: '<path d="M12 21c4-4.5 6.5-7.5 6.5-11a6.5 6.5 0 0 0-13 0c0 3.5 2.5 6.5 6.5 11Z"/><circle cx="12" cy="10" r="2"/>',
  mic: '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3"/>',
};
const icon = (name) => `<svg viewBox="0 0 24 24" aria-hidden="true">${icons[name]}</svg>`;
const mark = (site) => {
  const [color, sign] = marks[site];
  return `<span class="mark" style="background:${color}">${icons[sign] ? icon(sign) : sign}</span>`;
};

const gull = (x, y, w) =>
  `<path d="M${x - w} ${y}q${w / 2} ${-w * 0.7} ${w} 0q${w / 2} ${-w * 0.7} ${w} 0" fill="none" stroke="#5b3f5e" stroke-width="${w * 0.16}" stroke-linecap="round"/>`;
const row = (count, draw) => Array.from({ length: count }, (_, i) => draw(i)).join("");

/** The same pictures the screenshots show. See src/test/java/app/hinagi/screens/PretendWeb.kt. */
const pictures = {
  ferry: (id) => `<svg class="picture" viewBox="0 0 172 100" aria-hidden="true">
    <linearGradient id="${id}a" x2="0" y2="1"><stop stop-color="#faddb0"/><stop offset=".5" stop-color="#f3aa82"/><stop offset="1" stop-color="#db7f8c"/></linearGradient>
    <linearGradient id="${id}b" x2="0" y2="1"><stop stop-color="#a5668b"/><stop offset="1" stop-color="#2d4469"/></linearGradient>
    <path fill="url(#${id}a)" d="M0 0h172v64H0z"/>
    <circle cx="123.8" cy="51" r="27" fill="#fff5dc" opacity=".2"/><circle cx="123.8" cy="51" r="15" fill="#fff5dc"/>
    <path fill="#c0708a" d="M0 64V47C30 37 50 59 86 55q20 0 38 9Z"/><path fill="url(#${id}b)" d="M0 64h172v36H0z"/>
    ${row(6, (i) => `<path d="M${108.8 + 1.8 * i} ${67.5 + 5.5 * i}h${30 - 3.6 * i}" stroke="#ffe6be" stroke-opacity="${0.85 - 0.12 * i}" stroke-width="1.4" stroke-linecap="round"/>`)}
    <g transform="translate(24 71)"><path fill="#2b2e4b" d="M0-9h66L58 0H7ZM8-15.5h46v7H8ZM15-21.5h30v6.5H15ZM25-29h7.5v8H25Z"/><path fill="#e2694a" d="M25-27h7.5v2.5H25Z"/>
    <g fill="#ffe0a8">${row(9, (i) => `<circle cx="${12 + 4.75 * i}" cy="-12.2" r="1.1"/>`)}${row(6, (i) => `<circle cx="${18 + 4.75 * i}" cy="-18.4" r="1.1"/>`)}</g></g>
    ${gull(79, 20, 5)}${gull(93, 13, 3.5)}${gull(65, 11, 3)}</svg>`,
  pier: (id) => `<svg class="picture" viewBox="0 0 172 100" aria-hidden="true">
    <linearGradient id="${id}a" x2="0" y2="1"><stop stop-color="#b5dde4"/><stop offset="1" stop-color="#f4f0dc"/></linearGradient>
    <linearGradient id="${id}b" x2="0" y2="1"><stop stop-color="#78c2ba"/><stop offset="1" stop-color="#26748a"/></linearGradient>
    <path fill="url(#${id}a)" d="M0 0h172v60H0z"/><path fill="url(#${id}b)" d="M0 60h172v40H0z"/>
    <path fill="#fffbf0" d="m147.9 40 10 16.5h-10Z"/><path d="M142 58.8h15" stroke="#7d4e3c" stroke-width="2.5" stroke-linecap="round"/>
    ${row(6, (i) => `<path fill="#5f392d" d="M${8 + 20 * i} 55h2.6v30h-2.6z"/><path stroke="#7d4e3c" stroke-width="1.2" d="M${9.3 + 20 * i} 55V45"/>`)}
    <path stroke="#7d4e3c" stroke-width="1.2" d="M0 45h123.8"/><path fill="#7d4e3c" d="M0 55h123.8v4H0z"/>
    <g transform="translate(73.8 55)"><path fill="#fff9ec" d="M0-22h36V0H0z"/><path fill="#2f7f90" d="M5-16h8V0H5z"/><path fill="#f1c56b" d="M19-16h12v7.5H19z"/><path fill="#db6a4e" d="m-4-21 22-15 22 15Z"/></g>
    <path d="M20.6 78h13M68.8 90h13M117 76h13M151.4 88h13" stroke="#fff" stroke-opacity=".4" stroke-width="1.2" stroke-linecap="round"/></svg>`,
};
const sunrise =
  '<svg viewBox="20 20 68 68" aria-hidden="true"><path fill="#d9582f" d="M32 53.3a22 22 0 0 1 44 0Z"/><g stroke="currentColor" stroke-width="3.7" stroke-linecap="round"><path d="M36.6 60.5h34.8"/><path opacity=".7" d="M43 67.7h22"/><path opacity=".42" d="M49.6 74.9h8.8"/></g></svg>';

function article(name, id) {
  const { name: magazine, title, text } = t[name];
  const linked = (line) => line.replace(/\[(.+?)\]/, '<button type="button" data-do="peek">$1</button>');
  return `<div class="article"><div class="paper-name">${magazine}</div><div class="title">${title}</div>
    ${pictures[name](id)}${text.map((line) => `<p>${linked(line)}</p>`).join("")}</div>`;
}

// The window

const app = document.createElement("div");
app.className = "app";
let isPeeking = false;

const entry = ({ site, title }, index) => `
  <div class="row${index === space().selected ? " on" : ""}">
    <button type="button" data-do="select" data-index="${index}"${index === space().selected ? ' aria-current="page"' : ""}>${mark(site)}<b>${title}</b></button>
    <button type="button" class="close" data-do="close" data-index="${index}" aria-label="${t.close}: ${title}">${icon("cross")}</button>
  </div>`;

function draw() {
  const { tabs, selected, pinned } = space();
  const open = tabs[selected];
  const address = open && open.site !== "blank" ? `${open.site}.example` : "";
  const pill = `<div class="address">${icon("shield")}<span>${address}</span>${icon("dots")}</div>`;
  app.innerHTML = `
    <div class="side">
      <div class="tools"><button type="button" data-do="sidebar" aria-label="${t.sidebar}">${icon("sidebar")}</button>
        <span>${icon("back")}</span><span class="off">${icon("forward")}</span><span>${icon("reload")}</span></div>
      ${pill}
      <div class="essentials">${["music", "photos", "notes", "map"].map((site, i) => `<span class="${i % 2 ? "asleep" : ""}">${mark(site)}</span>`).join("")}</div>
      <div class="name">${icons[space().symbol] ? icon(space().symbol) : space().symbol}<span>${t.spaces[active]}</span></div>
      ${pinned ? `<div class="row asleep"><span>${mark(pinned.site)}<b>${pinned.title}</b></span></div>` : ""}
      <hr>
      <div class="row"><button type="button" data-do="new"><span class="mark" style="color:inherit">${icon("plus")}</span><b>${t.newTab}</b></button></div>
      ${tabs.map(entry).join("")}
      <div class="spaces">${spaces.map(({ symbol }, i) => `<button type="button" data-do="space" data-index="${i}" aria-pressed="${i === active}" aria-label="${t.spaces[i]}">${icons[symbol] ? icon(symbol) : symbol}</button>`).join("")}</div>
    </div>
    <div class="sheet">${open?.page ? article(open.page, "page") : `<div class="blank">${sunrise}</div>`}
      ${isPeeking ? `<div class="scrim" data-do="unpeek"></div><div class="peek" role="dialog" aria-label="${t.pier.title}">${article("pier", "peek")}
        <div class="bar"><button type="button" data-do="unpeek" aria-label="${t.close}">${icon("cross")}</button><span>${t.pier.title}<small>harbour.example</small></span>
        <button type="button" data-do="keep" aria-label="${t.openTab}">${icon("expand")}</button></div></div>` : ""}
    </div>
    <div class="dock"><button type="button" data-do="sidebar" aria-label="${t.sidebar}">${icon("sidebar")}</button>
      ${pill}<button type="button" data-do="new" aria-label="${t.newTab}">${icon("plus")}</button></div>`;
}

const isNarrow = () => app.clientWidth <= 700;
const addTab = (added) => (space().selected = space().tabs.push(added) - 1);

const actions = {
  sidebar: () => app.classList.toggle("compact"),
  select(index) {
    space().selected = index;
    if (isNarrow()) app.classList.add("compact");
  },
  close(index) {
    const { tabs, selected } = space();
    tabs.splice(index, 1);
    if (index < selected || selected === tabs.length) space().selected = Math.max(0, selected - 1);
  },
  new() {
    // More would not fit.
    if (space().tabs.length < 5) addTab(tab("blank", t.newTab));
  },
  space(index) {
    active = index;
    dress();
    showEditor();
  },
  peek: () => (isPeeking = true),
  unpeek: () => (isPeeking = false),
  keep: () => addTab(tab("harbour", t.pier.title, "pier")),
};

function act(name, index) {
  if (name !== "sidebar" && name !== "peek") isPeeking = false;
  actions[name](index);
  draw();
  // Drawing again has replaced the button that had the focus.
  const next = { peek: "unpeek", unpeek: "peek", keep: "select", close: "new" }[name] ?? name;
  const same = [...app.querySelectorAll(`button[data-do="${next}"]`)].filter((it) => it.offsetParent);
  const target = same.find((it) => it.dataset.index === String(index)) ?? same[0];
  target?.focus({ preventScroll: true });
}

const click = (event) => {
  const button = event.target.closest("[data-do]");
  if (button) act(button.dataset.do, button.dataset.index && Number(button.dataset.index));
};
let hold;
const release = () => clearTimeout(hold);
app.addEventListener("click", click);
app.addEventListener("pointerdown", (event) => {
  if (event.target.closest('[data-do="peek"]')) hold = setTimeout(() => act("peek"), 350);
});
app.addEventListener("pointerup", release);
app.addEventListener("pointercancel", release);
app.addEventListener("contextmenu", (event) => event.target.closest('[data-do="peek"]') && event.preventDefault());
app.addEventListener("keydown", (event) => event.key === "Escape" && isPeeking && act("unpeek"));

// The Space editor

const [swatches, textures, depth] = [$(".swatches"), $(".textures"), $("#depth")];

function showEditor() {
  const { look, preset } = space();
  swatches.innerHTML = Object.entries(presets)
    .map(([name, its], i) => `<button type="button" data-preset="${name}" aria-pressed="${name === preset}" aria-label="${t.presets[i]}" title="${t.presets[i]}" style="background:${swatch(its, night.matches)}"></button>`)
    .join("");
  textures.innerHTML = Object.entries(t.textures)
    .map(([name, label]) => `<button type="button" data-texture="${name}" aria-pressed="${name === look.texture}">${label}</button>`)
    .join("");
  depth.value = look.depth * 100;
  depth.style.setProperty("--at", `${depth.value}%`);
  depth.disabled = !look.tints.length;
}

swatches.addEventListener("click", ({ target }) => {
  const { preset } = target.dataset;
  if (!preset) return;
  Object.assign(space(), { preset, look: { ...presets[preset] } });
  dress();
  showEditor();
  $(`[data-preset="${preset}"]`).focus();
});
textures.addEventListener("click", ({ target }) => {
  if (!target.dataset.texture) return;
  space().look.texture = target.dataset.texture;
  dress(false);
  showEditor();
  $(`[data-texture="${target.dataset.texture}"]`).focus();
});
depth.addEventListener("input", () => {
  space().look.depth = depth.value / 100;
  depth.style.setProperty("--at", `${depth.value}%`);
  dress(false);
});
night.addEventListener("change", () => {
  dress(false);
  showEditor();
});

const backdrop = '<canvas class="field" aria-hidden="true"></canvas><div class="paper"></div>';
document.body.insertAdjacentHTML("afterbegin", backdrop);
$(".window").innerHTML = backdrop;
$(".window").append(app);
draw();
dress();
showEditor();

// Straight to the newest package. Without an answer, the buttons lead to the releases page.

fetch("https://api.github.com/repos/hakanviolet/Hinagi/releases/latest")
  .then((response) => (response.ok ? response.json() : Promise.reject()))
  .then(({ tag_name: tag, assets }) => {
    const apk = assets.find(({ name }) => name.endsWith(".apk"));
    if (!apk) return;
    document.querySelectorAll("a.button").forEach((link) => (link.href = apk.browser_download_url));
    $("#release").textContent = t.release(tag.replace(/^v/, ""), Math.round(apk.size / 1e6));
  })
  .catch(() => {});
