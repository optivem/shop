# AI test-gap review on pull requests

This demo runs Claude in GitHub Actions on a pull request: it reads the diff, lists the behaviour the change adds
or changes, looks for the acceptance and E2E tests that check it, and posts one comment naming the tests that are
missing or weak.

It is a demo and **opt-in**: it never runs on every pull request, and it **only comments**. It never fails a PR on
its findings and must never be made a required check. The shop is built with ATDD, so the tests should already be
written from the acceptance criteria before the code; the review is a second look, not a gate.

## How it works

The workflow is [`.github/workflows/ai-test-gap-review.yml`](../../.github/workflows/ai-test-gap-review.yml). It
runs [anthropics/claude-code-action](https://github.com/anthropics/claude-code-action) (pinned to a commit SHA) with
a focused prompt, written in the workflow itself:

1. Read the PR (`gh pr view`, `gh pr diff`).
2. List each changed behaviour (a rule, a validation, an error, a new flow); skip refactors, docs and CI.
3. For each, find the test that checks it: in the diff, then in the acceptance suites (Java, .NET, TypeScript),
   the E2E suites and the use-case acceptance criteria under `docs/shared/specs/use-cases/`.
4. Post one comment: a table of changed behaviour, covering test or "missing", and the missing checks, plus the
   test it would add for each gap (level, file, name, `UC-NNN.M` criterion).

Claude may only read the repo, write its comment to one file (`/tmp/test-gap-review.md`), and run `gh pr view`,
`gh pr diff` and `gh pr comment` (at most 25 turns, 15 minutes). The job's token can read the code and comment on PRs, nothing more.

## Setup

1. **Secret**: add an Anthropic API key as the repository secret `ANTHROPIC_API_KEY`
   (Settings > Secrets and variables > Actions). Without it a triggered run fails at its first step with a clear
   error; a normal push or PR never needs it, because nothing triggers the workflow then.
2. **Label**: create the trigger label once:

   ```bash
   gh label create ai-test-gap-review --description "Run the AI test-gap review (demo)" --color 5319e7
   ```

No GitHub App is needed: the action uses the workflow's own `GITHUB_TOKEN`.

## Running it

- **On a PR**: add the `ai-test-gap-review` label. Adding any other label skips the job. To review again after
  new commits, remove the label and add it back.
- **By hand**: Actions > ai-test-gap-review > Run workflow, with the PR number, or
  `gh workflow run ai-test-gap-review.yml -f pr-number=<N>`.

**Only PRs from branches of this repo.** The workflow's first step refuses a pull request from a fork, for both
triggers (label and Run workflow), before it reads the secret or checks anything out: it asks GitHub whether the PR
is cross-repository and fails the run with an error when it is, or when it cannot tell. The review checks out the
PR's own code, and Claude Code would load that code's `.claude/` settings (hooks), `.mcp.json` and `CLAUDE.md`
while holding the API key, so code from outside the repo is never run that way.

## Demo

1. Open a PR that adds a behaviour without its test, e.g. a new validation in the order service, with no
   acceptance test for it.
2. Add the `ai-test-gap-review` label and wait for the comment.
3. Check the comment: does it name the new behaviour, see that no acceptance test covers it, and propose the right
   test (level, file, criterion)? Then add the test and run the review again: the gap should be gone.

## Cost and limits

- Each run is one Claude session paid by the API key's account (a few cents to some tens of cents per PR, more for
  large diffs; `--max-turns 25` caps it). GitHub Actions minutes are those of a normal job.
- The review is an LLM judgment: it can miss gaps or name gaps that are not there. Treat it as a hint for the
  reviewer, never as a verdict.
- The PR's own text and code are input to the prompt, so a PR could try to steer the review. Its tools are limited
  to reading and commenting, so the worst case is a misleading comment.
