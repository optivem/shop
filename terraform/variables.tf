variable "region" {
  description = "GCP region for resources"
  type        = string
  default     = "us-central1"
}

variable "github_repo" {
  description = "GitHub repository in format 'owner/repo'"
  type        = string
}

variable "system_name" {
  description = "Name for the GCP project (project ID gets a random suffix). Empty = derived from github_repo"
  type        = string
  default     = ""

  validation {
    condition     = var.system_name == "" || can(regex("^[a-z][a-z0-9-]{2,12}[a-z0-9]$", var.system_name))
    error_message = "system_name must be 4-14 chars: lowercase letters, digits, hyphens; start with a letter."
  }
}

variable "environment" {
  description = "Environment this project serves (setup-gcp.sh --env): shown in the project's display name and an environment label. Empty = a single project for the whole system"
  type        = string
  default     = ""

  validation {
    condition     = can(regex("^([a-z][a-z0-9-]{0,19})?$", var.environment))
    error_message = "environment must be empty or match [a-z][a-z0-9-]{0,19}."
  }
}

variable "database_provider" {
  description = "Database provider of the system (database.provider in cloud.yaml): none creates no <system>-db secret"
  type        = string
  default     = "neon"

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]*$", var.database_provider))
    error_message = "database_provider must be a provider name such as neon or none."
  }
}

variable "keycloak" {
  description = "Whether the system has sign-in (Keycloak): creates its secrets. null = detected, true when docker/keycloak/Dockerfile exists"
  type        = bool
  default     = null
}

variable "billing_account_id" {
  description = "GCP billing account ID"
  type        = string
}

variable "billing_kill_switch_amount" {
  description = "Monthly cost (in the billing account's currency) at which the kill-switch unlinks the project from billing"
  type        = number
  default     = 5

  validation {
    condition     = var.billing_kill_switch_amount >= 1 && floor(var.billing_kill_switch_amount) == var.billing_kill_switch_amount
    error_message = "billing_kill_switch_amount must be a whole number of at least 1."
  }
}
