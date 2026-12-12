# terraform init -backend=false && terraform test   (providers mocked: no AWS credentials needed)

mock_provider "aws" {
  mock_data "aws_caller_identity" {
    defaults = { account_id = "123456789012" }
  }
  mock_data "aws_elastic_beanstalk_solution_stack" {
    defaults = { name = "64bit Amazon Linux 2023 v4.4.0 running Docker" }
  }
}

override_resource {
  target = aws_cloudformation_stack.bundles
  values = { outputs = { BucketName = "crowdflow-test-n8n-bundles-123456789012" } }
}

mock_provider "archive" {
  mock_data "archive_file" {
    defaults = { output_md5 = "0123456789abcdef0123456789abcdef", output_path = "bundle.zip" }
  }
}

variables {
  name             = "crowdflow-test-n8n"
  vpc_id           = "vpc-123"
  subnet_ids       = ["subnet-a", "subnet-b"]
  instance_profile = "LabInstanceProfile"
  service_role_arn = "arn:aws:iam::123456789012:role/LabRole"
  files            = { "docker-compose.yml" = "services: {}" }
  environment      = { DB_PASSWORD = "secret", KAFKA_BROKERS = "kafka:9092" }
}

run "single_instance_with_the_lab_roles_and_the_environment_properties" {
  command = plan

  assert {
    condition     = contains([for s in aws_elastic_beanstalk_environment.this.setting : s.value if s.name == "EnvironmentType"], "SingleInstance")
    error_message = "QA runs one instance (no load balancer cost)"
  }

  assert {
    condition     = contains([for s in aws_elastic_beanstalk_environment.this.setting : s.value if s.name == "ServiceRole"], "arn:aws:iam::123456789012:role/LabRole")
    error_message = "the Learner Lab does not allow creating the Beanstalk service role"
  }

  assert {
    condition     = length([for s in aws_elastic_beanstalk_environment.this.setting : s if s.namespace == "aws:elasticbeanstalk:application:environment"]) == 2
    error_message = "every environment property must reach the app"
  }

  assert {
    condition     = jsondecode(aws_cloudformation_stack.bundles.template_body).Resources.Bucket.Properties.PublicAccessBlockConfiguration.RestrictPublicBuckets
    error_message = "the bundle bucket must never be public"
  }

  assert {
    condition     = aws_elastic_beanstalk_application_version.this.name == "crowdflow-test-n8n-0123456789ab"
    error_message = "a new version must be created when the bundle changes"
  }
}

run "the_bundle_needs_a_compose_file" {
  command = plan

  variables {
    files = { "README.md" = "nothing to run" }
  }

  expect_failures = [var.files]
}
