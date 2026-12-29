data "aws_ssm_parameter" "image" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64"
}

resource "aws_eip" "server" {
  domain = "vpc"
}

resource "aws_eip_association" "server" {
  allocation_id = aws_eip.server.id
  instance_id   = aws_instance.server.id
}

resource "aws_instance" "server" {
  ami                         = data.aws_ssm_parameter.image.value
  instance_type               = var.instance_type
  subnet_id                   = aws_subnet.public.id
  vpc_security_group_ids      = [aws_security_group.server.id]
  iam_instance_profile        = aws_iam_instance_profile.server.name
  associate_public_ip_address = true # to reach the internet before the fixed address is attached

  metadata_options {
    http_tokens = "required"
    # One step: a program in a container cannot ask for the permissions of the server
    http_put_response_hop_limit = 1
  }

  root_block_device {
    volume_type = "gp3"
    volume_size = 30
    encrypted   = true
  }

  user_data = templatefile("${path.module}/first-start.sh", {
    region         = var.region
    registry       = local.registry
    bucket         = aws_s3_bucket.files.bucket
    address        = local.address
    operator_email = var.operator_email
  })

  lifecycle {
    # A newer image would replace the server, and its disk holds the data
    ignore_changes = [ami, user_data]
  }

  depends_on = [aws_route_table_association.public]
}

# What GitHub may run on the server: this, and nothing else
resource "aws_ssm_document" "deploy" {
  name            = "terrawatch-deploy"
  document_type   = "Command"
  document_format = "YAML"
  content = yamlencode({
    schemaVersion = "2.2"
    description   = "Installs one version of TerraWatch"
    parameters = {
      version = { type = "String", allowedPattern = "^[a-z0-9][a-z0-9-]{0,60}$" }
    }
    mainSteps = [{
      action = "aws:runShellScript"
      name   = "deploy"
      inputs = {
        timeoutSeconds = "1800"
        runCommand = [
          "set -eu",
          "export HOME=/root",
          "cloud-init status --wait > /dev/null || true",
          "folder=/opt/terrawatch/releases/{{ version }}",
          "mkdir -p $folder",
          "aws s3 cp --only-show-errors s3://${aws_s3_bucket.files.bucket}/releases/{{ version }}.tgz /tmp/release.tgz",
          "tar -xzf /tmp/release.tgz -C $folder",
          "$folder/infra/server/deploy.sh {{ version }}",
        ]
      }
    }]
  })
}
