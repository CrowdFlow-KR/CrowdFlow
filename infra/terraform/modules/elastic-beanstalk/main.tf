# A Docker Compose app on Elastic Beanstalk (PaaS): AWS runs the instance, the Docker platform and
# the deployments; we only ship a zip with docker-compose.yml and the files it mounts.
# Environment properties reach docker-compose.yml as ${VARIABLES}.

data "aws_caller_identity" "current" {}

data "aws_elastic_beanstalk_solution_stack" "docker" {
  most_recent = true
  name_regex  = "^64bit Amazon Linux 2023 (.*) running Docker$"
}

# --- Source bundle ----------------------------------------------------------
data "archive_file" "bundle" {
  type        = "zip"
  output_path = "${path.root}/.build/${var.name}.zip"

  dynamic "source" {
    for_each = var.files
    content {
      filename = source.key
      content  = source.value
    }
  }
}

resource "aws_s3_bucket" "bundles" {
  bucket        = "${var.name}-eb-${data.aws_caller_identity.current.account_id}"
  force_destroy = true # only holds rebuildable bundles
}

resource "aws_s3_bucket_public_access_block" "bundles" {
  bucket                  = aws_s3_bucket.bundles.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_object" "bundle" {
  bucket = aws_s3_bucket.bundles.id
  key    = "${var.name}-${data.archive_file.bundle.output_md5}.zip"
  source = data.archive_file.bundle.output_path
  etag   = data.archive_file.bundle.output_md5
}

resource "aws_elastic_beanstalk_application" "this" {
  name        = var.name
  description = var.description
}

# A new version (and a rolling redeploy) whenever any bundled file changes.
resource "aws_elastic_beanstalk_application_version" "this" {
  name        = "${var.name}-${substr(data.archive_file.bundle.output_md5, 0, 12)}"
  application = aws_elastic_beanstalk_application.this.name
  bucket      = aws_s3_bucket.bundles.id
  key         = aws_s3_object.bundle.key
}

# --- Network ------------------------------------------------------------------
# Beanstalk adds its own security group for HTTP; this one gives the instance an identity that
# databases and brokers can allow.
resource "aws_security_group" "this" {
  name        = "${var.name}-sg"
  description = "Identity of the ${var.name} Beanstalk instances"
  vpc_id      = var.vpc_id

  tags = { Name = "${var.name}-sg" }
}

resource "aws_vpc_security_group_egress_rule" "all" {
  security_group_id = aws_security_group.this.id
  description       = "Image pulls, databases and brokers"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

# --- Environment --------------------------------------------------------------
locals {
  settings = [
    { namespace = "aws:elasticbeanstalk:environment", name = "EnvironmentType", value = "SingleInstance" },
    { namespace = "aws:elasticbeanstalk:environment", name = "ServiceRole", value = var.service_role_arn },
    { namespace = "aws:autoscaling:launchconfiguration", name = "IamInstanceProfile", value = var.instance_profile },
    { namespace = "aws:autoscaling:launchconfiguration", name = "InstanceType", value = var.instance_type },
    { namespace = "aws:autoscaling:launchconfiguration", name = "SecurityGroups", value = aws_security_group.this.id },
    { namespace = "aws:autoscaling:launchconfiguration", name = "RootVolumeSize", value = "20" },
    { namespace = "aws:autoscaling:launchconfiguration", name = "DisableIMDSv1", value = "true" },
    { namespace = "aws:ec2:vpc", name = "VPCId", value = var.vpc_id },
    { namespace = "aws:ec2:vpc", name = "Subnets", value = join(",", var.subnet_ids) },
    { namespace = "aws:ec2:vpc", name = "AssociatePublicIpAddress", value = "true" },
    { namespace = "aws:elasticbeanstalk:healthreporting:system", name = "SystemType", value = "basic" },
    { namespace = "aws:elasticbeanstalk:cloudwatch:logs", name = "StreamLogs", value = "true" },
    { namespace = "aws:elasticbeanstalk:cloudwatch:logs", name = "RetentionInDays", value = "7" },
  ]
}

resource "aws_elastic_beanstalk_environment" "this" {
  name                = var.name
  application         = aws_elastic_beanstalk_application.this.name
  solution_stack_name = data.aws_elastic_beanstalk_solution_stack.docker.name
  version_label       = aws_elastic_beanstalk_application_version.this.name
  tier                = "WebServer"

  dynamic "setting" {
    for_each = local.settings
    content {
      namespace = setting.value.namespace
      name      = setting.value.name
      value     = setting.value.value
    }
  }

  # Values may be secrets: iterate over the (non-secret) names only.
  dynamic "setting" {
    for_each = nonsensitive(toset(keys(var.environment)))
    content {
      namespace = "aws:elasticbeanstalk:application:environment"
      name      = setting.value
      value     = var.environment[setting.value]
    }
  }

  tags = { Service = var.name }
}
