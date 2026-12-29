output "website" {
  value = "https://${local.address}"
}

output "server_ip" {
  value = aws_eip.server.public_ip
}

output "bucket" {
  value = aws_s3_bucket.files.bucket
}

output "github_variables" {
  description = "Add these in GitHub: Settings, Secrets and variables, Actions, Variables"
  value = {
    AWS_REGION   = var.region
    AWS_ROLE     = aws_iam_role.github.arn
    AWS_REGISTRY = local.registry
    AWS_BUCKET   = aws_s3_bucket.files.bucket
    AWS_SERVER   = aws_instance.server.id
  }
}
