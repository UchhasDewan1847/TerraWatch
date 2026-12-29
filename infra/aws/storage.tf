resource "aws_ecr_repository" "images" {
  for_each             = toset(["gateway", "core", "ingestion", "notification", "assistant", "web", "ml", "postgres"])
  name                 = "terrawatch-${each.key}"
  image_tag_mutability = "IMMUTABLE" # a version never changes, so going back really goes back
  force_delete         = true        # GitHub can build them again
  image_scanning_configuration {
    scan_on_push = true
  }
}

resource "aws_ecr_lifecycle_policy" "images" {
  for_each   = aws_ecr_repository.images
  repository = each.value.name
  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "Keep the last 10 versions"
      selection    = { tagStatus = "any", countType = "imageCountMoreThan", countNumber = 10 }
      action       = { type = "expire" }
    }]
  })
}

# Backups and release files. "terraform destroy" refuses to delete it while it holds anything
resource "aws_s3_bucket" "files" {
  bucket = "terrawatch-${local.account}-${var.region}"
}

resource "aws_s3_bucket_public_access_block" "files" {
  bucket                  = aws_s3_bucket.files.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_lifecycle_configuration" "files" {
  bucket = aws_s3_bucket.files.id
  rule {
    id     = "old-backups"
    status = "Enabled"
    filter {
      prefix = "backups/"
    }
    expiration {
      days = 30
    }
  }
  rule {
    id     = "old-releases"
    status = "Enabled"
    filter {
      prefix = "releases/"
    }
    expiration {
      days = 90
    }
  }
}
