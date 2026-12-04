import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

function luminance(hex: string): number {
  const parts = hex.replace('#', '').match(/../g);
  assert.ok(parts && parts.length === 3, `Invalid hex: ${hex}`);
  const [r, g, b] = parts.map((x) => {
    const c = parseInt(x, 16) / 255;
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function contrastRatio(fg: string, bg: string): number {
  const l1 = luminance(fg);
  const l2 = luminance(bg);
  return (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05);
}

function extractVars(block: string): Record<string, string> {
  const vars: Record<string, string> = {};
  for (const m of block.matchAll(/(--color-[a-z-]+)\s*:\s*(#[0-9a-fA-F]{6})\s*;/g)) {
    vars[m[1]] = m[2];
  }
  return vars;
}

test('P2 Block 1: index.css defines missing utilities and reduced-motion rules', () => {
  const css = fs.readFileSync(path.resolve(process.cwd(), 'src/index.css'), 'utf8');
  assert.match(css, /\.shadow-glow\s*\{/);
  assert.match(css, /\.animate-gpu-pulse\s*\{/);
  assert.match(css, /\.animate-fadeIn\s*\{/);
  assert.match(css, /--color-amber-alert\s*:/);
  assert.match(css, /\[data-theme="light"\]\s+\.neon-card\s*\{/);
  assert.match(css, /\[data-theme="light"\]\s+\.bg-iris-violet\.text-paper/);
  assert.match(css, /@media\s*\(prefers-reduced-motion:\s*reduce\)/);
});

test('P2 Block 1: Light mode tokens meet WCAG AA (>= 4.5:1) on carbon and obsidian surfaces', () => {
  const css = fs.readFileSync(path.resolve(process.cwd(), 'src/index.css'), 'utf8');
  const lightMatch = css.match(/\[data-theme="light"\]\s*\{([\s\S]*?)\}/);
  assert.ok(lightMatch, 'Expected [data-theme="light"] block');
  const light = extractVars(lightMatch[1]);

  const fgTokens = [
    '--color-paper',
    '--color-bone',
    '--color-mist',
    '--color-fog',
    '--color-ash',
    '--color-acid-lime',
    '--color-pulse-green',
    '--color-coral-red',
    '--color-signal-teal',
    '--color-iris-violet',
    '--color-lavender',
    '--color-amber-alert',
  ];

  for (const token of fgTokens) {
    assert.ok(light[token], `Missing light token ${token}`);
    const onCarbon = contrastRatio(light[token], light['--color-carbon']);
    const onObsidian = contrastRatio(light[token], light['--color-obsidian']);
    assert.ok(onCarbon >= 4.5, `${token} on carbon (${onCarbon.toFixed(2)}:1) must be >= 4.5:1`);
    assert.ok(onObsidian >= 4.5, `${token} on obsidian (${onObsidian.toFixed(2)}:1) must be >= 4.5:1`);
  }

  assert.ok(contrastRatio('#ffffff', light['--color-iris-violet']) >= 4.5);
  assert.ok(contrastRatio('#ffffff', light['--color-coral-red']) >= 4.5);
  assert.ok(contrastRatio(light['--color-void'], light['--color-signal-teal']) >= 4.5);
});

test('P2 Block 1: Dark mode tokens preserve WCAG AA (>= 4.5:1) on carbon surface', () => {
  const css = fs.readFileSync(path.resolve(process.cwd(), 'src/index.css'), 'utf8');
  const rootMatch = css.match(/:root\s*\{([\s\S]*?)\}/);
  assert.ok(rootMatch, 'Expected :root block');
  const dark = extractVars(rootMatch[1]);

  for (const token of [
    '--color-paper',
    '--color-bone',
    '--color-mist',
    '--color-fog',
    '--color-acid-lime',
    '--color-pulse-green',
    '--color-coral-red',
    '--color-signal-teal',
    '--color-iris-violet',
    '--color-lavender',
    '--color-amber-alert',
  ]) {
    const r = contrastRatio(dark[token], dark['--color-carbon']);
    assert.ok(r >= 4.5, `Dark ${token} on carbon (${r.toFixed(2)}:1) must be >= 4.5:1`);
  }
});
