/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

// The colours of a Space, computed as the app does it. See src/main/java/app/hinagi/color.

const tint = (hue, vivid) => ({ hue, vivid });
const field = (tints, depth, texture = "grain", strength = 0.4) => ({ tints, depth, texture, strength });

export const presets = {
  dawn: field([tint(52, 0.92), tint(18, 0.7), tint(300, 0.55)], 0.72),
  tide: field([tint(205, 0.8), tint(168, 0.6)], 0.66),
  moss: field([tint(128, 0.72), tint(95, 0.62)], 0.62, "washi", 0.5),
  wisteria: field([tint(296, 0.72), tint(262, 0.72)], 0.68),
  persimmon: field([tint(44, 1)], 0.7, "linen", 0.35),
  plum: field([tint(350, 0.8), tint(318, 0.65), tint(28, 0.6)], 0.68),
  harvest: field([tint(86, 0.88), tint(58, 0.75)], 0.66, "linen", 0.3),
  lagoon: field([tint(184, 0.85), tint(232, 0.85), tint(150, 0.55)], 0.7),
  dusk: field([tint(268, 0.85), tint(338, 0.72), tint(54, 0.7)], 0.76),
  mist: field([tint(236, 0.25), tint(150, 0.18)], 0.5, "washi", 0.45),
  ink: field([], 0, "washi", 0.55),
};

// OKLab, as [l, a, b]

const lch = (l, c, hue) => [l, c * Math.cos((hue * Math.PI) / 180), c * Math.sin((hue * Math.PI) / 180)];
const mix = (from, to, amount) => from.map((value, i) => value + (to[i] - value) * amount);

function linear([l, a, b]) {
  const x = (l + 0.3963377774 * a + 0.2158037573 * b) ** 3;
  const y = (l - 0.1055613458 * a - 0.0638541728 * b) ** 3;
  const z = (l - 0.0894841775 * a - 1.291485548 * b) ** 3;
  return [
    4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z,
    -1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z,
    -0.0041960863 * x - 0.7034186147 * y + 1.707614701 * z,
  ];
}

const fits = (rgb) => rgb.every((value) => value > -0.0005 && value < 1.0005);

/** [r, g, b], 0 to 255. Colours sRGB cannot show lose chroma, never lightness or hue. */
function rgb([l, a, b]) {
  let low = 0;
  let high = 1;
  if (fits(linear([l, a, b]))) low = 1;
  else
    for (let i = 0; i < 14; i++) {
      const middle = (low + high) / 2;
      if (fits(linear([l, a * middle, b * middle]))) low = middle;
      else high = middle;
    }
  return linear([l, a * low, b * low]).map((value) => {
    const v = Math.min(1, Math.max(0, value));
    return Math.round((v <= 0.0031308 ? 12.92 * v : 1.055 * v ** (1 / 2.4) - 0.055) * 255);
  });
}

const luminance = (color) => {
  const [r, g, b] = color.map((c) => (c / 255 <= 0.04045 ? c / 255 / 12.92 : ((c / 255 + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};
const contrast = (first, second) => {
  const [low, high] = [luminance(first) + 0.05, luminance(second) + 0.05].sort((a, b) => a - b);
  return high / low;
};
const over = (color, alpha, ground) => ground.map((value, i) => value + (color[i] - value) * alpha);

// The field

const tones = {
  light: { paper: [0.955, 0.001, 0.006], lightness: 0.83, chroma: 0.115 },
  dark: { paper: [0.205, 0.002, -0.008], lightness: 0.36, chroma: 0.095 },
};

/** Where each tint sits: [tint, x, y, lift]. A single one gets a second, darker anchor. */
const anchors = [
  [[0, 0.1, 0, 0.02], [0, 0.95, 1, -0.04]],
  [[0, 0.02, 0.05, 0], [1, 0.98, 0.95, 0]],
  [[0, 0, 0.02, 0], [1, 1.02, 0.4, 0], [2, 0.15, 1, 0]],
];

const dye = ({ hue, vivid }, tone, lift = 0) => lch(tone.lightness + lift, tone.chroma * vivid, hue);

function colorAt({ tints, depth }, x, y, tone) {
  if (!tints.length) return tone.paper;
  const sum = [0, 0, 0];
  let total = 0;
  for (const [index, ax, ay, lift] of anchors[tints.length - 1]) {
    const weight = Math.exp(-((x - ax) ** 2 + (y - ay) ** 2) / 0.42);
    dye(tints[index], tone, lift).forEach((value, i) => (sum[i] += value * weight));
    total += weight;
  }
  return mix(tone.paper, sum.map((value) => value / total), 0.18 + 0.82 * depth);
}

/** size × size colours, row by row. */
export function render(look, size, dark) {
  const tone = dark ? tones.dark : tones.light;
  return Array.from({ length: size * size }, (_, i) =>
    rgb(colorAt(look, ((i % size) + 0.5) / size, (Math.floor(i / size) + 0.5) / size, tone)),
  );
}

// The colours of everything on it

const css = (color, alpha = 1) => `rgb(${color.map(Math.round).join(" ")} / ${alpha.toFixed(3)})`;

/** Custom properties for the page. */
export function scheme(look, dark) {
  const tone = dark ? tones.dark : tones.light;
  const samples = render(look, 9, dark);
  const darkInk = rgb([0.24, 0.002, -0.012]);
  const lightInk = rgb([0.965, 0.001, 0.004]);
  const worst = (ink) => Math.min(...samples.map((ground) => contrast(ground, ink)));
  const ink = worst(lightInk) > worst(darkInk) ? lightInk : darkInk;
  const pebble = dark ? 0.1 : 0.065;
  const buttons = samples.map((ground) => over(ink, pebble, ground));

  /** Ink as faint as `from`, or as strong as it takes to be read everywhere. */
  const legible = (from, needed) => {
    let alpha = from;
    while (alpha < 0.94 && buttons.some((ground) => contrast(over(ink, alpha, ground), ground) < needed)) alpha += 0.02;
    return css(ink, alpha);
  };

  const lead = look.tints[0] ?? tint(60, 0);
  const panel = rgb(mix(dark ? [0.255, 0.002, -0.008] : [0.985, 0.0005, 0.003], dye(lead, tone), 0.07));
  const onPanel = dark ? lightInk : darkInk;
  const white = [255, 255, 255];
  let lightness = dark ? 0.74 : 0.56;
  let accent;
  do {
    accent = rgb(lch(lightness, 0.14 * lead.vivid, lead.hue));
    lightness += dark ? 0.02 : -0.02;
  } while (contrast(accent, panel) < 4.5 && lightness > 0.1 && lightness < 0.97);

  return {
    "--ground": css(samples[40]),
    "--ink": css(ink, 0.94),
    "--muted": legible(0.66, 4.6),
    "--faint": legible(0.4, 3),
    "--hairline": css(ink, 0.13),
    "--pebble": css(ink, pebble),
    "--pressed": css(ink, dark ? 0.18 : 0.13),
    "--selected": dark ? css(lightInk, 0.2) : css(white, 0.82),
    "--accent": css(accent),
    "--on-accent": css(contrast(accent, white) >= contrast(accent, darkInk) ? white : darkInk),
    "--panel": css(panel),
    "--on-panel": css(onPanel),
    "--on-panel-muted": css(onPanel, 0.72),
    "--panel-hairline": css(onPanel, 0.12),
  };
}

/** A round sample of the look for the row of colours. */
export function swatch(look, dark) {
  const tone = dark ? tones.dark : tones.light;
  const [from, to] = [[0.05, 0.05], [0.95, 0.9]].map(([x, y]) => css(rgb(colorAt(look, x, y, tone))));
  return `linear-gradient(135deg, ${from}, ${to})`;
}

// Paper

const SIZE = 192;

function random(seed) {
  return () => {
    seed = (seed + 0x6d2b79f5) | 0;
    let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const reliefs = {
  grain: (next, normal) => Float32Array.from({ length: SIZE * SIZE }, () => normal() * 0.42),
  washi(next, normal) {
    const tile = Float32Array.from({ length: SIZE * SIZE }, () => normal() * 0.14);
    const wrap = (value) => ((value % SIZE) + SIZE) % SIZE;
    for (let fibre = 0; fibre < 130; fibre++) {
      let x = next() * SIZE;
      let y = next() * SIZE;
      let heading = next() * 2 * Math.PI;
      const bend = normal() * 0.022;
      const length = 24 + Math.floor(next() * 72);
      const height = next() < 1 / 3 ? -0.4 : 0.55;
      for (let step = 0; step < length; step++) {
        const [left, top] = [Math.floor(x), Math.floor(y)];
        const [fx, fy] = [x - left, y - top];
        const body = height * Math.sin((Math.PI * step) / length);
        for (const [dx, dy, share] of [[0, 0, (1 - fx) * (1 - fy)], [1, 0, fx * (1 - fy)], [0, 1, (1 - fx) * fy], [1, 1, fx * fy]])
          tile[wrap(top + dy) * SIZE + wrap(left + dx)] += body * share;
        x += Math.cos(heading);
        y += Math.sin(heading);
        heading += bend;
      }
    }
    return tile;
  },
  linen(next, normal) {
    const threads = () => Array.from({ length: SIZE / 4 }, () => 0.75 + next() * 0.5);
    const [warp, weft] = [threads(), threads()];
    return Float32Array.from({ length: SIZE * SIZE }, (_, i) => {
      const [x, y] = [i % SIZE, Math.floor(i / SIZE)];
      const [column, row] = [x >> 2, y >> 2];
      const crossing =
        (column + row) % 2
          ? Math.sin((Math.PI * ((y % 4) + 0.5)) / 4) * weft[row]
          : Math.sin((Math.PI * ((x % 4) + 0.5)) / 4) * warp[column];
      return crossing * 0.9 - 0.55 + normal() * 0.08;
    });
  },
};

const tiles = {};

/** The texture as a CSS image. */
export function texture({ texture: name, strength }) {
  if (!reliefs[name] || !strength) return "none";
  return (tiles[name + strength] ??= (() => {
    const next = random(26);
    const normal = () => Math.sqrt(-2 * Math.log(1 - next())) * Math.cos(2 * Math.PI * next());
    const canvas = Object.assign(document.createElement("canvas"), { width: SIZE, height: SIZE });
    const context = canvas.getContext("2d");
    const image = context.createImageData(SIZE, SIZE);
    reliefs[name](next, normal).forEach((height, i) => {
      image.data.fill(height > 0 ? 255 : 0, i * 4, i * 4 + 3);
      image.data[i * 4 + 3] = Math.min(1, Math.abs(height)) * 58 * strength;
    });
    context.putImageData(image, 0, 0);
    return `url(${canvas.toDataURL()})`;
  })());
}
