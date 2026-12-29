resource "aws_budgets_budget" "monthly" {
  name         = "terrawatch"
  budget_type  = "COST"
  limit_amount = tostring(var.monthly_budget)
  limit_unit   = "USD"
  time_unit    = "MONTHLY"

  cost_types {
    include_credit = false # warn about what is used, also while free credits still pay for it
  }

  dynamic "notification" {
    for_each = { ACTUAL = 50, FORECASTED = 100 }
    content {
      comparison_operator        = "GREATER_THAN"
      notification_type          = notification.key
      threshold                  = notification.value
      threshold_type             = "PERCENTAGE"
      subscriber_email_addresses = [var.operator_email]
    }
  }
}
