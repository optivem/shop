#!/usr/bin/env python3
"""Fails when a job that calls a local reusable workflow (uses: ./.github/workflows/<file>)
grants fewer permissions than the union the called workflow's jobs request.
A job without its own `permissions` gets the workflow-level ones; a workflow with no
`permissions` key at all is skipped (its token defaults come from repo settings).
Prints the caller, the job and the missing permission."""
import glob
import os
import sys

import yaml

RANK = {"none": 0, "read": 1, "write": 2}
ALL = ["actions", "attestations", "checks", "contents", "deployments", "id-token", "issues",
       "models", "discussions", "packages", "pages", "pull-requests", "repository-projects",
       "security-events", "statuses"]


def norm(p):
    if p == "read-all":
        return {k: 1 for k in ALL}
    if p == "write-all":
        return {k: 2 for k in ALL}
    return {k: RANK.get(str(v), 0) for k, v in (p or {}).items()}


def load(path):
    with open(path, encoding="utf-8") as f:
        doc = yaml.safe_load(f) or {}
    return doc if isinstance(doc, dict) else {}


def effective(doc, job):
    if "permissions" in job:
        return norm(job["permissions"])
    if "permissions" in doc:
        return norm(doc["permissions"])
    return None


def main():
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    os.chdir(root)
    errors = []
    for caller in sorted(glob.glob(".github/workflows/*.yml")):
        doc = load(caller)
        for name, job in (doc.get("jobs") or {}).items():
            uses = str(job.get("uses", ""))
            if not uses.startswith("./.github/workflows/"):
                continue
            granted = effective(doc, job)
            if granted is None:
                continue
            called = load(uses[2:])
            needed = {}
            for cjob in (called.get("jobs") or {}).values():
                for perm, lvl in (effective(called, cjob) or {}).items():
                    needed[perm] = max(needed.get(perm, 0), lvl)
            for perm, lvl in sorted(needed.items()):
                if lvl > granted.get(perm, 0):
                    want = [k for k, v in RANK.items() if v == lvl][0]
                    errors.append(f"ERROR: {caller} job '{name}' calls {uses} but does not grant "
                                  f"'{perm}: {want}' (granted: {perm}: "
                                  f"{[k for k, v in RANK.items() if v == granted.get(perm, 0)][0]})")
    for e in errors:
        print(e, file=sys.stderr)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
