# AI test-gap review on pull requests

This demo runs Claude Code on your own PC against a pull request: it reads the diff, lists the behaviour the change
adds or changes, looks for the acceptance and E2E tests that check it, and posts one comment naming the tests that
are missing or weak.

It runs only on the PC, never in CI: no workflow starts Claude and the repo needs no Anthropic secret. It is a demo
and **opt-in**: you run it by hand for the PR you pick, and it **only comments**. It never fails a PR on its
findings and is never a check. The shop is built with ATDD, so the tests should already be written from the
acceptance criteria before the code; the review is a second look, not a gate.

## How it works

The script is [`scripts/ai-test-gap-review.sh`](../../scripts/ai-test-gap-review.sh). It runs `claude -p` with a
focused prompt, written in the script itself:

1. Read the PR (`gh pr view`, `gh pr diff`).
2. List each changed behaviour (a rule, a validation, an error, a new flow); skip refactors, docs and CI.
3. For each, find the test that checks it: in the diff, then in the acceptance suites (Java, .NET, TypeScript),
   the E2E suites and the use-case acceptance criteria under `docs/shared/specs/use-cases/`.
4. Post one comment: a table of changed behaviour, covering test or "missing", and the missing checks, plus the
   test it would add for each gap (level, file, name, `UC-NNN.M` criterion).

Claude may only read the repo, write its comment to one file (`.tmp/ai-test-gap-review/pr-<N>.md`, git-ignored),
and run `gh pr view`, `gh pr diff` and `gh pr comment` (at most 25 turns). It reads the change through `gh pr diff`
and never checks out the PR's code, so it runs with your own checkout's Claude Code settings, not the PR's.

## Setup

- **Claude Code** (`claude`), logged in to your own plan.
- **GitHub CLI** (`gh`), logged in with rights to comment on the repo's pull requests.

## Running it

From a checkout of this repo (the default branch is fine):

```bash
scripts/ai-test-gap-review.sh <pr-number>
```

`--dry-run` prints the prompt and the `claude` command and runs nothing. To review again after new commits, run it
again; each run posts a new comment.

## Demo

1. Open a PR that adds a behaviour without its test, e.g. a new validation in the order service, with no
   acceptance test for it.
2. Run `scripts/ai-test-gap-review.sh <pr-number>` and wait for the comment.
3. Check the comment: does it name the new behaviour, see that no acceptance test covers it, and propose the right
   test (level, file, criterion)? Then add the test and run the review again: the gap should be gone.

## Cost and limits

- Each run is one Claude Code session on your own plan (`--max-turns 25` caps it); nothing runs in GitHub Actions.
- The review is an LLM judgment: it can miss gaps or name gaps that are not there. Treat it as a hint for the
  reviewer, never as a verdict.
- The PR's own text and code are input to the prompt, so a PR could try to steer the review. Its tools are limited
  to reading and commenting, so the worst case is a misleading comment.
