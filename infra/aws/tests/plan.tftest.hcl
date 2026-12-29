# Plans everything against a pretended AWS: no account needed, nothing is created
mock_provider "aws" {
  mock_data "aws_caller_identity" {
    defaults = { account_id = "123456789012" }
  }
  mock_resource "aws_eip" {
    defaults = { public_ip = "203.0.113.7" }
  }
  mock_resource "aws_iam_openid_connect_provider" {
    defaults = { arn = "arn:aws:iam::123456789012:oidc-provider/token.actions.githubusercontent.com" }
  }
}

variables {
  operator_email = "operator@example.com"
  github_subject = "repo:me@1/terrawatch@2:ref:refs/heads/main"
}

run "a_server_without_a_domain" {
  command = apply

  assert {
    condition     = output.website == "https://203-0-113-7.sslip.io"
    error_message = "The address must contain the IP address of the server"
  }
  assert {
    condition     = toset([for rule in aws_vpc_security_group_ingress_rule.web : rule.from_port]) == toset([80, 443])
    error_message = "Only the website may be public"
  }
  assert {
    condition     = strcontains(aws_instance.server.user_data, "SITE_ADDRESS=203-0-113-7.sslip.io")
    error_message = "The server must know its own address"
  }
  assert {
    condition     = jsondecode(aws_iam_role.github.assume_role_policy).Statement[0].Condition.StringEquals["token.actions.githubusercontent.com:sub"] == "repo:me@1/terrawatch@2:ref:refs/heads/main"
    error_message = "Only the main branch of one repository may deploy"
  }
}

run "a_domain_of_your_own" {
  command = apply
  variables {
    domain = "terrawatch.example.com"
  }
  assert {
    condition     = output.website == "https://terrawatch.example.com"
    error_message = "The domain must be used"
  }
}

run "never_every_branch" {
  command = plan
  variables {
    github_subject = "repo:me@1/terrawatch@2:*"
  }
  expect_failures = [var.github_subject]
}
