#!/usr/bin/env bash
# Sourced by setup-gcp.sh — recovers a project the billing kill-switch has unlinked (billing-kill-switch.tf).
#
# Terraform can't do this itself: with billing off, Secret Manager and Cloud Storage refuse even the
# reads Terraform needs to plan (BILLING_DISABLED), so the plan fails before it could link billing again.
# Order matters: the budget is raised first, because a budget notice arrives within minutes and would
# unlink billing again if the limit were still below this month's cost.

# Polls an API that needs billing until it answers, because billing takes a few minutes to propagate
_wait_for_billing() {
  local project="$1" err="" i
  for i in $(seq 1 30); do
    if err=$(gcloud secrets list --project="$project" --limit=1 --format="value(name)" 2>&1 > /dev/null); then
      echo "  ✅ Billing active on $project"
      return 0
    fi
    echo "  ⏳ Waiting for billing to propagate ($i/30)..."
    sleep 20
  done
  echo "❌ Billing still not active on $project after 10 minutes. Last error:" >&2
  echo "$err" >&2
  echo "   Wait a few minutes and re-run the same command." >&2
  return 1
}

# Args: billing account, billing project (for gcloud quota), amount, auto-approve (true/false), and the
# environment (--env; empty: the whole system). With an environment the project is that GitHub Environment's
# GCP_PROJECT_ID (its own project), else the repo-level one (optivem/shop#457).
# No-op on first setup (no GCP_PROJECT_ID variable yet) or while billing is still linked.
restore_billing_if_killed() {
  local billing_account="$1" billing_project="$2" amount="$3" auto_approve="$4" environment="${5:-}"
  local project system_name enabled budget budget_units currency answer
  local var_args=(GCP_PROJECT_ID ${environment:+--env "$environment"})

  # A missing variable means first setup; any other gh failure (auth, network) must not pass as that
  if ! project=$(gh variable get "${var_args[@]}" 2>&1); then
    if [[ "$project" == *"not found"* ]]; then
      echo "  ✅ No existing project yet (first setup${environment:+ of $environment})"
      return 0
    fi
    echo "❌ 'gh variable get ${var_args[*]}' failed: $project" >&2
    return 1
  fi
  enabled=$(gcloud billing projects describe "$project" --billing-project="$billing_project" --format="value(billingEnabled)")
  if [[ "$enabled" == "True" ]]; then
    echo "  ✅ Billing linked on $project"
    return 0
  fi

  echo "  ⚠️  Billing is unlinked on $project: the kill-switch has fired (or billing was removed by hand)"
  system_name=$(gh variable get SYSTEM_NAME)
  if [[ -n "$environment" ]]; then
    # Every environment's budget has the same display name, so pick the one whose filter holds this project
    # (optivem/shop#470); none, or more than one, is an error.
    local project_number matches
    project_number=$(gcloud projects describe "$project" --format="value(projectNumber)")
    matches=$(gcloud billing budgets list --billing-account="$billing_account" --billing-project="$billing_project" --format=json \
      | jq -r --arg want "${system_name} kill-switch" --arg p "projects/${project_number}" \
          '.[] | select(.displayName == $want and ((.budgetFilter.projects // []) | index($p))) | .name')
    if [[ -n "$matches" && "$(wc -l <<<"$matches")" -gt 1 ]]; then
      echo "❌ More than one '${system_name} kill-switch' budget on billing account $billing_account holds project $project:" >&2
      echo "$matches" >&2
      echo "   Delete the extra budget, or link billing by hand: gcloud billing projects link $project --billing-account=$billing_account" >&2
      return 1
    fi
    budget="$matches"
  else
    # Matched here, not with --filter: gcloud's filter doesn't match a display name containing a space
    budget=$(gcloud billing budgets list --billing-account="$billing_account" --billing-project="$billing_project" \
      --format="value(name,displayName)" | awk -F'\t' -v want="${system_name} kill-switch" '$2 == want { print $1; exit }')
  fi
  if [[ -z "$budget" ]]; then
    echo "❌ No '${system_name} kill-switch' budget for project $project on billing account $billing_account." >&2
    echo "   Link billing by hand: gcloud billing projects link $project --billing-account=$billing_account" >&2
    return 1
  fi
  budget_units=$(gcloud billing budgets describe "$budget" --billing-project="$billing_project" --format="value(amount.specifiedAmount.units)")
  currency=$(gcloud billing budgets describe "$budget" --billing-project="$billing_project" --format="value(amount.specifiedAmount.currencyCode)")

  if (( amount <= budget_units )); then
    echo ""
    echo "⚠️  The limit stays at $amount $currency. If this month's cost is already over it, the next budget notice"
    echo "   unlinks billing again within minutes. Raise it, e.g.: BILLING_KILL_SWITCH_AMOUNT=$((budget_units * 5)) ./setup-gcp.sh"
    echo "   (Keeping it is fine once a new month has started.)"
    if [[ "$auto_approve" != "true" ]]; then
      ask "Link billing again at $amount $currency anyway? (yes/no) " answer || answer=""
      [[ "$answer" == "yes" ]] || { echo "Aborted."; return 1; }
    fi
  else
    echo "  Raising the kill-switch limit: $budget_units -> $amount $currency..."
    gcloud billing budgets update "$budget" --billing-project="$billing_project" --budget-amount="${amount}${currency}"
  fi

  _link_until_it_holds "$project" "$billing_account" "$billing_project"
}

# A notice sent before the budget raise propagated still carries the old limit, and the function
# unlinks billing on it (seen 2026-11-18: unlinked ~2 min after the re-link). So after linking,
# watch billing for 5 minutes and link again if a late notice removed it.
_link_until_it_holds() {
  local project="$1" billing_account="$2" billing_project="$3" attempt i enabled
  for attempt in 1 2 3; do
    echo "  Linking $project to billing account $billing_account (attempt $attempt/3)..."
    gcloud billing projects link "$project" --billing-account="$billing_account" --billing-project="$billing_project"
    _wait_for_billing "$project" || return 1
    echo "  Watching billing for 5 minutes in case a late budget notice (with the old limit) unlinks it..."
    for i in $(seq 1 10); do
      sleep 30
      enabled=$(gcloud billing projects describe "$project" --billing-project="$billing_project" --format="value(billingEnabled)")
      [[ "$enabled" == "True" ]] || { echo "  ⚠️  A late budget notice unlinked billing again"; continue 2; }
    done
    echo "  ✅ Billing stayed linked on $project"
    return 0
  done
  echo "❌ Billing keeps getting unlinked on $project. Check the kill-switch log:" >&2
  echo "   gcloud logging read 'resource.labels.service_name=\"billing-kill-switch\"' --project=$project --freshness=1h --limit=10" >&2
  echo "   If the notices show the new limit, this month's cost is over it: raise BILLING_KILL_SWITCH_AMOUNT further." >&2
  return 1
}

# True when the terraform output in $1 holds the propagation 403 of the kill-switch function itself: an Error line
# with Google's permission text, and the "with google_cloudfunctions2_function.billing_kill_switch" line that names
# the failed resource. Progress lines ("...billing_kill_switch: Creating...") and other errors do not count.
_is_propagation_403() {
  grep -Eq 'Error.*(Caller does not have required permission|Propagation of the new permission)' "$1" \
    && grep -Eq '^(│|[[:space:]])*with google_cloudfunctions2_function\.billing_kill_switch,' "$1"
}

# Prints the update/delete changes of the saved plan $1, one per line (nothing for a create-only plan)
_plan_risky_changes() {
  terraform show -json "$1" \
    | jq -r '.resource_changes[]? | select(.change.actions | index("update") or index("delete")) | "    \(.change.actions | join("/")): \(.address)"'
}

# Applies the saved plan. On a brand-new project, Google refuses the kill-switch function's Eventarc trigger with a
# 403 ("Caller does not have required permission to use project ... Propagation of the new permission may take a
# few minutes") until the new IAM grants have propagated, and that can outlast any fixed wait. So only that 403 is
# retried (re-planned each time, because a partly applied plan is stale), with exponential backoff up to 60 s,
# for at most 20 minutes; any other error, or the timeout, fails loudly.
# Args: the plan file, then the -var arguments the plan was made with.
apply_retrying_propagation_403() {
  local plan="$1"; shift
  local deadline=$((SECONDS + 1200)) delay=5 log project risky
  log=$(mktemp)
  project=$(terraform show -json "$plan" | jq -r '[.resource_changes[]? | select(.address == "google_project.this") | .change.after.project_id][0] // "unknown"')

  until terraform apply "$plan" 2>&1 | tee "$log" && [[ ${PIPESTATUS[0]} -eq 0 ]]; do
    if ! _is_propagation_403 "$log"; then
      rm -f "$log"
      return 1   # not the propagation 403: do not retry
    fi
    if (( SECONDS + delay > deadline )); then
      echo "❌ Project $project: the billing kill-switch function is still refused with a 403 after 20 minutes." >&2
      echo "   Missing permission: the new project's IAM grants (Eventarc / Cloud Run invoker, Cloud Build builder) have not propagated." >&2
      echo "   Wait a few minutes and re-run the same command." >&2
      rm -f "$log"
      return 1
    fi
    echo "  ⏳ Kill-switch function refused with a 403 on $project (IAM propagating); retrying in ${delay}s..."
    sleep "$delay"
    delay=$((delay * 2 > 60 ? 60 : delay * 2))
    terraform plan "${@}" -out="$plan" > /dev/null || { rm -f "$log"; return 1; }
    # setup-gcp.sh asks before applying an update or delete; the re-plan is applied without asking, so only a
    # create-only one is
    risky=$(_plan_risky_changes "$plan")
    if [[ -n "$risky" ]]; then
      echo "❌ Project $project: the re-plan after the kill-switch 403 changes or deletes existing resources:" >&2
      echo "$risky" >&2
      echo "   Not applied without confirmation. Re-run ./setup-gcp.sh: it shows the plan and asks." >&2
      rm -f "$log"
      return 1
    fi
  done
  rm -f "$log"
}
