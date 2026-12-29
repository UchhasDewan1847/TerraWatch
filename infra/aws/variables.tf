variable "region" {
  description = "Where everything runs. Frankfurt by default"
  type        = string
  default     = "eu-central-1"
}

variable "instance_type" {
  description = "Must be an ARM type (t4g, m7g, ...). All containers together need about 3 GB"
  type        = string
  default     = "t4g.medium"
}

variable "operator_email" {
  description = "Signs in as the operator of the platform, and gets the cost warnings"
  type        = string
}

variable "monthly_budget" {
  description = "In US dollars. AWS sends an email when the costs come close. It does not switch anything off"
  type        = number
  default     = 40
}

variable "domain" {
  description = "Your own domain, if you have one. Point it at the address that 'terraform output' shows"
  type        = string
  default     = ""
}

variable "github_subject" {
  description = "Who may deploy, exactly as GitHub writes it. See docs/09-aws.md, section 1"
  type        = string
  validation {
    condition     = can(regex("^repo:[^*?]+:ref:refs/heads/main$", var.github_subject))
    error_message = "Must look like repo:OWNER@123/REPOSITORY@456:ref:refs/heads/main, without * or ?."
  }
}
