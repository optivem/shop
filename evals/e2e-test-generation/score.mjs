// Deterministic scoring for one generated E2E test: which expected checks the
// spec file contains, which forbidden patterns it uses, and whether it compiled
// and ran green. No LLM judge: the same file always gets the same score.

/** The checks a case's test must contain: the common ones, then the case's own. */
export function checksFor(evalSet, evalCase) {
  return [...(evalSet.common ?? []), ...(evalCase.expectedChecks ?? [])];
}

/** Matches the spec source against the case's expected checks and the set's forbidden patterns. */
export function scoreSource(source, evalSet, evalCase) {
  const checks = checksFor(evalSet, evalCase).map((check) => ({
    name: check.name,
    passed: new RegExp(check.pattern).test(source),
  }));
  const violations = (evalSet.forbidden ?? [])
    .filter((rule) => new RegExp(rule.pattern).test(source))
    .map((rule) => rule.name);
  const passedChecks = checks.filter((check) => check.passed).length;
  return { checks, violations, passedChecks, totalChecks: checks.length };
}

/**
 * Combines the static score with the build and run outcome.
 * `typecheck` and `green` are true, false, or null when that step did not run.
 * A case passes when the file exists, every check is present, nothing forbidden
 * is used, and neither the typecheck nor the run failed.
 */
export function caseResult({ id, exists, staticScore, typecheck = null, green = null }) {
  if (!exists) {
    return { id, exists: false, passed: false, coverage: 0, typecheck, green, checks: [], violations: [] };
  }
  const { checks, violations, passedChecks, totalChecks } = staticScore;
  const coverage = totalChecks === 0 ? 1 : passedChecks / totalChecks;
  const passed = coverage === 1 && violations.length === 0 && typecheck !== false && green !== false;
  return { id, exists: true, passed, coverage, typecheck, green, checks, violations };
}

/** Totals over all cases. */
export function summarize(results) {
  const total = results.length;
  const passed = results.filter((r) => r.passed).length;
  const coverage = total === 0 ? 0 : results.reduce((sum, r) => sum + r.coverage, 0) / total;
  return { total, passed, coverage };
}

function flag(value) {
  if (value === null) return 'not run';
  return value ? 'yes' : 'no';
}

/** A markdown report of one eval run. */
export function toMarkdown(run) {
  const { summary } = run;
  const lines = [
    `# E2E test generation eval: ${run.runId}`,
    '',
    `- Mode: ${run.mode}`,
    `- Agent: ${run.agent}`,
    `- Cases passed: ${summary.passed} of ${summary.total}`,
    `- Average check coverage: ${(summary.coverage * 100).toFixed(0)}%`,
    '',
    '| Case | Passed | Checks | Typecheck | Runs green | Missing checks | Forbidden |',
    '|------|--------|--------|-----------|------------|----------------|-----------|',
  ];
  for (const r of run.results) {
    const missing = r.checks.filter((c) => !c.passed).map((c) => c.name);
    const checks = r.exists ? `${r.checks.length - missing.length}/${r.checks.length}` : 'no file';
    lines.push(
      `| ${r.id} | ${r.passed ? 'yes' : 'no'} | ${checks} | ${flag(r.typecheck)} | ${flag(r.green)} | ${missing.join(', ') || '-'} | ${r.violations.join(', ') || '-'} |`,
    );
  }
  return `${lines.join('\n')}\n`;
}
