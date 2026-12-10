import { test } from 'node:test';
import assert from 'node:assert/strict';
import { caseResult, scoreSource, summarize, toMarkdown } from './score.mjs';

const evalSet = {
  common: [{ name: 'checks the outcome', pattern: '\\.shouldSucceed\\(\\)' }],
  forbidden: [{ name: 'no fixed waits', pattern: 'waitForTimeout\\(' }],
};
const evalCase = {
  id: 'view-order',
  expectedChecks: [{ name: 'views the order', pattern: '\\.when\\(\\)\\s*\\.viewOrder\\(\\)' }],
};

test('a spec with every check and nothing forbidden scores full coverage', () => {
  const score = scoreSource('scenario.when()\n  .viewOrder().then().shouldSucceed();', evalSet, evalCase);
  assert.equal(score.passedChecks, 2);
  assert.equal(score.totalChecks, 2);
  assert.deepEqual(score.violations, []);
  const result = caseResult({ id: 'view-order', exists: true, staticScore: score, typecheck: true, green: true });
  assert.equal(result.passed, true);
  assert.equal(result.coverage, 1);
});

test('a missing check lowers coverage and fails the case', () => {
  const score = scoreSource('scenario.when().viewOrder();', evalSet, evalCase);
  const result = caseResult({ id: 'view-order', exists: true, staticScore: score });
  assert.equal(result.coverage, 0.5);
  assert.equal(result.passed, false);
});

test('a forbidden pattern fails the case even with every check', () => {
  const score = scoreSource('await page.waitForTimeout(500); scenario.when().viewOrder().then().shouldSucceed();', evalSet, evalCase);
  assert.deepEqual(score.violations, ['no fixed waits']);
  assert.equal(caseResult({ id: 'view-order', exists: true, staticScore: score }).passed, false);
});

test('a failed typecheck or a red run fails the case; a step that did not run does not', () => {
  const score = scoreSource('scenario.when().viewOrder().then().shouldSucceed();', evalSet, evalCase);
  assert.equal(caseResult({ id: 'x', exists: true, staticScore: score, typecheck: false }).passed, false);
  assert.equal(caseResult({ id: 'x', exists: true, staticScore: score, typecheck: true, green: false }).passed, false);
  assert.equal(caseResult({ id: 'x', exists: true, staticScore: score, typecheck: true, green: null }).passed, true);
});

test('a case with no generated file scores zero', () => {
  const result = caseResult({ id: 'x', exists: false });
  assert.equal(result.passed, false);
  assert.equal(result.coverage, 0);
});

test('summary and report count the cases', () => {
  const results = [
    caseResult({ id: 'a', exists: true, staticScore: { checks: [{ name: 'c', passed: true }], violations: [], passedChecks: 1, totalChecks: 1 } }),
    caseResult({ id: 'b', exists: false }),
  ];
  const summary = summarize(results);
  assert.deepEqual(summary, { total: 2, passed: 1, coverage: 0.5 });
  const md = toMarkdown({ runId: 'r1', mode: 'agent', agent: 'claude', summary, results });
  assert.match(md, /Cases passed: 1 of 2/);
  assert.match(md, /\| b \| no \| no file \|/);
});
