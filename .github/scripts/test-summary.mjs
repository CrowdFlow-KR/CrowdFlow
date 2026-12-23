#!/usr/bin/env node
// Writes a Markdown table of test results to the job summary, so the evidence of every run can be read
// on the pull request without opening the logs.
// usage: node .github/scripts/test-summary.mjs "<title>" <report files...>
// Reads JUnit XML (Surefire, Failsafe, Newman, Playwright, Vitest), Jest JSON (--json) and the plain
// output of `terraform test -no-color`. Missing files are ignored; it never fails the job by itself.
import { appendFileSync, existsSync, readFileSync } from 'node:fs';
import { basename, relative } from 'node:path';

const [title, ...files] = process.argv.slice(2);
const suites = [];
const failed = [];

const attrs = (text) => Object.fromEntries([...text.matchAll(/([\w:-]+)="([^"]*)"/g)].map((m) => [m[1], m[2]]));
const num = (v) => Number.parseInt(v ?? '0', 10) || 0;
const unescape = (s) => s.replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');

function readJUnit(text) {
  for (const m of text.matchAll(/<testsuite\b([^>]*?)(\/>|>([\s\S]*?)<\/testsuite>)/g)) {
    const a = attrs(m[1]);
    const body = m[3] ?? '';
    const tests = num(a.tests);
    if (tests === 0 && !body.includes('<testcase')) continue;
    suites.push({
      name: unescape(a.name ?? '?'),
      tests,
      failures: num(a.failures) + num(a.errors),
      skipped: num(a.skipped ?? a.disabled),
      time: Number.parseFloat(a.time ?? '0') || 0,
    });
    for (const c of body.matchAll(/<testcase\b([^>]*?)(\/>|>([\s\S]*?)<\/testcase>)/g)) {
      if (/<(failure|error)\b/.test(c[3] ?? '')) failed.push(`${unescape(a.name ?? '')} › ${unescape(attrs(c[1]).name ?? '?')}`);
    }
  }
}

function readJest(json) {
  for (const r of json.testResults ?? []) {
    const cases = r.assertionResults ?? [];
    suites.push({
      name: r.name ? relative(process.cwd(), r.name).replace(/\\/g, '/') : '?',
      tests: cases.length,
      failures: cases.filter((c) => c.status === 'failed').length,
      skipped: cases.filter((c) => c.status === 'pending' || c.status === 'skipped').length,
      time: ((r.endTime ?? 0) - (r.startTime ?? 0)) / 1000,
    });
    for (const c of cases) if (c.status === 'failed') failed.push(c.fullName ?? c.title);
  }
}

function readTerraform(text, file) {
  const module = basename(file).replace(/^tftest-/, '').replace(/\.txt$/, '');
  const runs = [...text.matchAll(/run "([^"]+)"\.\.\. (pass|fail|skip)/g)];
  if (runs.length === 0) return;
  suites.push({
    name: module,
    tests: runs.length,
    failures: runs.filter((r) => r[2] === 'fail').length,
    skipped: runs.filter((r) => r[2] === 'skip').length,
    time: 0,
  });
  for (const r of runs) if (r[2] === 'fail') failed.push(`${module} › ${r[1]}`);
}

for (const file of files) {
  if (!existsSync(file)) continue;
  const text = readFileSync(file, 'utf8');
  if (file.endsWith('.json')) {
    try { readJest(JSON.parse(text)); } catch { /* not a Jest report */ }
  } else if (file.endsWith('.txt')) {
    readTerraform(text, file);
  } else {
    readJUnit(text);
  }
}

const total = suites.reduce((t, s) => ({
  tests: t.tests + s.tests, failures: t.failures + s.failures, skipped: t.skipped + s.skipped, time: t.time + s.time,
}), { tests: 0, failures: 0, skipped: 0, time: 0 });
const passed = total.tests - total.failures - total.skipped;
const icon = total.tests === 0 ? '⚠️' : total.failures > 0 ? '❌' : '✅';

const out = [`### ${icon} ${title}`, ''];
if (total.tests === 0) {
  out.push('No test reports were found.');
} else {
  out.push('| Tests | Passed | Failed | Skipped | Suites | Time |', '|---|---|---|---|---|---|');
  out.push(`| ${total.tests} | ${passed} | ${total.failures} | ${total.skipped} | ${suites.length} | ${total.time.toFixed(1)} s |`, '');
  if (failed.length) out.push('**Failed:**', ...failed.slice(0, 30).map((f) => `- ${f}`), '');
  out.push('<details><summary>Suites</summary>', '', '| Suite | Tests | Failed | Skipped |', '|---|---|---|---|');
  for (const s of [...suites].sort((x, y) => x.name.localeCompare(y.name))) {
    out.push(`| ${s.name.replace(/\|/g, '\\|')} | ${s.tests} | ${s.failures} | ${s.skipped} |`);
  }
  out.push('', '</details>');
}
out.push('');

const text = out.join('\n');
if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, text + '\n');
console.log(text);
