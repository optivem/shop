#!/usr/bin/env node
// Runs the E2E test generation eval: for each case in cases.json, asks Claude Code
// (headless, `claude -p`) to write an e2e test for the acceptance criterion, then
// scores the file deterministically (expected checks present, nothing forbidden,
// typecheck passes, the test runs green on the API and UI channels).
//
// Usage (from anywhere in the repo):
//   node evals/e2e-test-generation/run-eval.mjs                  # agent run, all cases
//   node evals/e2e-test-generation/run-eval.mjs --case view-order --case cancel-order
//   node evals/e2e-test-generation/run-eval.mjs --skip-run       # no running stack: static checks + typecheck only
//   node evals/e2e-test-generation/run-eval.mjs --reference      # score the hand-written reference tests, no agent
//   options: --max-turns <n> (default 30), --model <name> (passed to claude)
//
// Results go to evals/e2e-test-generation/runs/<run id>/ (results.json, results.md and
// each generated spec); the folder is git-ignored. Copy a run's results.md into
// baseline.md to record it.

import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync, renameSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';
import { caseResult, scoreSource, summarize, toMarkdown } from './score.mjs';

const evalDir = dirname(fileURLToPath(import.meta.url));
const repoRoot = join(evalDir, '..', '..');
const systemTestDir = join(repoRoot, 'system-test', 'typescript');
const e2eDir = join(systemTestDir, 'tests', 'latest', 'e2e');
const isWindows = process.platform === 'win32';

const CHANNEL_RUNS = [
  { CHANNEL: 'API' },
  { CHANNEL: 'UI', CHANNEL_MODE: 'static' },
];

const AGENT_TOOLS = ['Read', 'Glob', 'Grep', 'Write', 'Edit', 'mcp__playwright'];

function parseArgs(argv) {
  const options = { cases: [], reference: false, skipRun: false, maxTurns: '30', model: null };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === '--case') options.cases.push(argv[++i]);
    else if (arg === '--reference') options.reference = true;
    else if (arg === '--skip-run') options.skipRun = true;
    else if (arg === '--max-turns') options.maxTurns = argv[++i];
    else if (arg === '--model') options.model = argv[++i];
    else {
      console.error(`Unknown argument '${arg}'. See the usage at the top of run-eval.mjs.`);
      process.exit(2);
    }
  }
  return options;
}

function run(command, args, { cwd, env, input } = {}) {
  const result = spawnSync(command, args, {
    cwd,
    env: { ...process.env, ...env },
    input,
    encoding: 'utf8',
    shell: isWindows,
    maxBuffer: 64 * 1024 * 1024,
  });
  if (result.error) throw result.error;
  return { ok: result.status === 0, stdout: result.stdout ?? '', stderr: result.stderr ?? '' };
}

function promptFor(evalCase, specPath) {
  return [
    `Write one Playwright e2e test for this acceptance criterion of the shop (${evalCase.useCase}):`,
    '',
    `  ${evalCase.criterion}`,
    '',
    `Write it to ${specPath} and change no other file.`,
    'Follow the existing e2e tests in system-test/typescript/tests/latest/e2e/: import from ./base/fixtures.js,',
    'run the test on the UI and API channels with forChannels, and use only the existing DSL in',
    'system-test/typescript/src/testkit/dsl (given/when/then), never raw page locators or fixed waits.',
    'If the shop is running, you may use the Playwright MCP browser to see the flow first.',
  ].join('\n');
}

function runAgent(evalCase, specPath, options) {
  const args = ['-p', '--output-format', 'json', '--permission-mode', 'acceptEdits', '--max-turns', options.maxTurns, '--allowedTools', AGENT_TOOLS.join(',')];
  if (options.model) args.push('--model', options.model);
  const result = run('claude', args, { cwd: repoRoot, input: promptFor(evalCase, specPath) });
  try {
    const output = JSON.parse(result.stdout);
    return { ok: result.ok && !output.is_error, turns: output.num_turns ?? null, costUsd: output.total_cost_usd ?? null };
  } catch {
    return { ok: false, turns: null, costUsd: null, error: (result.stderr || result.stdout).slice(-2000) };
  }
}

function typecheck() {
  return run('npm', ['run', 'typecheck'], { cwd: systemTestDir }).ok;
}

function runsGreen(specRelative) {
  return CHANNEL_RUNS.every(
    (env) => run('npx', ['--no-install', 'playwright', 'test', '--project=e2e-test', '--retries=0', specRelative], { cwd: systemTestDir, env }).ok,
  );
}

function changedFiles() {
  const status = run('git', ['status', '--porcelain', '--untracked-files=all'], { cwd: repoRoot });
  return new Set(status.stdout.split('\n').filter(Boolean).map((line) => line.slice(3).trim()));
}

function evaluateReference(evalSet, evalCase) {
  const path = join(repoRoot, evalCase.reference);
  if (!existsSync(path)) return caseResult({ id: evalCase.id, exists: false });
  const staticScore = scoreSource(readFileSync(path, 'utf8'), evalSet, evalCase);
  return caseResult({ id: evalCase.id, exists: true, staticScore });
}

function evaluateWithAgent(evalSet, evalCase, options, runDir) {
  const specFile = join(e2eDir, `eval-${evalCase.id}.spec.ts`);
  const specRepoPath = relative(repoRoot, specFile).replace(/\\/g, '/');
  const specRelative = relative(systemTestDir, specFile).replace(/\\/g, '/');
  rmSync(specFile, { force: true });

  const before = changedFiles();
  const agent = runAgent(evalCase, specRepoPath, options);
  const stray = [...changedFiles()].filter((file) => !before.has(file) && file !== specRepoPath);

  let result;
  if (!existsSync(specFile)) {
    result = caseResult({ id: evalCase.id, exists: false });
  } else {
    const staticScore = scoreSource(readFileSync(specFile, 'utf8'), evalSet, evalCase);
    const typecheckOk = typecheck();
    const green = options.skipRun || !typecheckOk ? null : runsGreen(specRelative);
    result = caseResult({ id: evalCase.id, exists: true, staticScore, typecheck: typecheckOk, green });
    renameSync(specFile, join(runDir, `${evalCase.id}.spec.ts`));
  }
  if (stray.length > 0) result.violations.push(`changed other files: ${stray.join(', ')}`);
  if (stray.length > 0) result.passed = false;
  return { ...result, agent };
}

function main() {
  const options = parseArgs(process.argv.slice(2));
  const evalSet = JSON.parse(readFileSync(join(evalDir, 'cases.json'), 'utf8'));
  const unknown = options.cases.filter((id) => !evalSet.cases.some((c) => c.id === id));
  if (unknown.length > 0) {
    console.error(`Unknown case(s): ${unknown.join(', ')}`);
    process.exit(2);
  }
  const cases = options.cases.length > 0 ? evalSet.cases.filter((c) => options.cases.includes(c.id)) : evalSet.cases;

  const runId = new Date().toISOString().replace(/[:.]/g, '-');
  const runDir = join(evalDir, 'runs', runId);
  mkdirSync(runDir, { recursive: true });

  const results = [];
  for (const evalCase of cases) {
    console.log(`case ${evalCase.id} ...`);
    const result = options.reference ? evaluateReference(evalSet, evalCase) : evaluateWithAgent(evalSet, evalCase, options, runDir);
    console.log(`  passed: ${result.passed}, coverage: ${(result.coverage * 100).toFixed(0)}%`);
    results.push(result);
  }

  const summary = summarize(results);
  const report = {
    runId,
    mode: options.reference ? 'reference (hand-written tests, static checks only)' : `agent${options.skipRun ? ' (no test run)' : ''}`,
    agent: options.reference ? 'none' : `claude -p${options.model ? ` --model ${options.model}` : ''}`,
    summary,
    results,
  };
  writeFileSync(join(runDir, 'results.json'), `${JSON.stringify(report, null, 2)}\n`);
  writeFileSync(join(runDir, 'results.md'), toMarkdown(report));
  console.log(`\n${summary.passed} of ${summary.total} cases passed. Results: ${relative(repoRoot, runDir)}`);
  process.exit(summary.passed === summary.total ? 0 : 1);
}

main();
