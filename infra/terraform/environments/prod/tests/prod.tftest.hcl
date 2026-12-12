# Plan-level tests of the Prod environment. Providers are mocked, so they run in CI without AWS
# credentials:  terraform init -backend=false && terraform test
# They check the rules we rely on (security, routing, secrets), not AWS itself.

mock_provider "aws" {
  mock_data "aws_availability_zones" {
    defaults = { names = ["us-east-1a", "us-east-1b", "us-east-1c"] }
  }
  mock_data "aws_caller_identity" {
    defaults = { account_id = "123456789012" }
  }
  mock_data "aws_iam_role" {
    defaults = { arn = "arn:aws:iam::123456789012:role/LabRole" }
  }
  mock_resource "aws_secretsmanager_secret" {
    defaults = { arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mock" }
  }
  mock_resource "aws_lb_target_group" {
    defaults = { arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/mock/1" }
  }
}

mock_provider "archive" {}
mock_provider "random" {}
mock_provider "tls" {}

variables {
  aws_account_id = "123456789012"
  image_tag      = "abc123"
}

run "the_four_services_are_deployed" {
  command = plan

  # Tests run in the "default" workspace, which the check rightly flags.
  expect_failures = [check.known_account]

  assert {
    condition     = keys(local.services) == ["alert", "auth", "notification", "venue"]
    error_message = "the four microservices run on ECS"
  }
}

run "auth_reads_its_secrets_from_secrets_manager" {
  command = plan

  # Tests run in the "default" workspace, which the check rightly flags.
  expect_failures = [check.known_account]

  assert {
    condition     = alltrue([for name in ["DB_PASSWORD", "ADMIN_PASSWORD", "JWT_PRIVATE_KEY", "JWT_PUBLIC_KEY"] : contains(keys(local.services.auth.secrets), name)])
    error_message = "auth must receive its passwords and keys as ECS secrets"
  }

  assert {
    condition     = length(setintersection(keys(local.services.auth.environment), ["DB_PASSWORD", "ADMIN_PASSWORD", "JWT_PRIVATE_KEY"])) == 0
    error_message = "secrets must never be plain environment variables"
  }

  assert {
    condition     = local.services.auth.image == "123456789012.dkr.ecr.us-east-1.amazonaws.com/crowdflow/auth:abc123"
    error_message = "auth must run the image of this account's ECR with the requested tag"
  }
}

run "auth_uses_its_rds_database" {
  command = plan

  # The RDS address is only known after apply; pin the module outputs to test the wiring.
  override_module {
    target = module.auth_db
    outputs = {
      jdbc_url          = "jdbc:postgresql://crowdflow-prod-auth-db.example.us-east-1.rds.amazonaws.com:5432/auth"
      username          = "crowdflow"
      secret_arn        = "arn:aws:secretsmanager:us-east-1:123456789012:secret:crowdflow-prod-auth/db"
      address           = "crowdflow-prod-auth-db.example.us-east-1.rds.amazonaws.com"
      port              = 5432
      security_group_id = "sg-db"
    }
  }

  # Tests run in the "default" workspace, which the check rightly flags.
  expect_failures = [check.known_account]

  assert {
    condition     = local.services.auth.environment.DB_URL == "jdbc:postgresql://crowdflow-prod-auth-db.example.us-east-1.rds.amazonaws.com:5432/auth"
    error_message = "auth must use its own database on RDS"
  }

  assert {
    condition     = local.services.auth.secrets.DB_PASSWORD == "arn:aws:secretsmanager:us-east-1:123456789012:secret:crowdflow-prod-auth/db:password::"
    error_message = "the RDS password comes from the secret the database module created"
  }

  assert {
    condition     = local.services.auth.health_check_grace_seconds >= 60
    error_message = "Spring Boot needs time to start before the ALB health check counts"
  }
}

run "alb_routes_each_api_to_its_service" {
  command = plan

  # Tests run in the "default" workspace, which the check rightly flags.
  expect_failures = [check.known_account]

  assert {
    condition     = contains(keys(module.alb.target_group_arns), "auth") && contains(keys(module.alb.target_group_arns), "venue")
    error_message = "the ALB needs a target group per service"
  }
}

run "venue_uses_its_own_rds_kafka_and_the_jwks_of_auth" {
  command = plan

  # Tests run in the "default" workspace, which the check rightly flags.
  expect_failures = [check.known_account]

  # ALB DNS and the Kafka DNS name are only known after apply; pin the module outputs to test the wiring.
  override_module {
    target = module.alb
    outputs = {
      dns_name          = "crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com"
      security_group_id = "sg-alb"
      listener_arn      = "arn:aws:elasticloadbalancing:us-east-1:123456789012:listener/app/alb/1/2"
      direct_urls = {
        auth         = "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8081"
        venue        = "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8082"
        alert        = "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8084"
        notification = "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8085"
      }
      target_group_arns = {
        web          = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/web/1"
        auth         = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/auth/1"
        venue        = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/venue/1"
        alert        = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/alert/1"
        notification = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/notification/1"
      }
    }
  }

  override_module {
    target = module.kafka
    outputs = {
      bootstrap_brokers = "kafka.crowdflow.local:9092"
      security_group_id = "sg-kafka"
      service_name      = "kafka"
    }
  }

  override_module {
    target = module.venue_db
    outputs = {
      jdbc_url          = "jdbc:postgresql://crowdflow-prod-venue-db.example.us-east-1.rds.amazonaws.com:5432/venue"
      username          = "crowdflow"
      secret_arn        = "arn:aws:secretsmanager:us-east-1:123456789012:secret:crowdflow-prod-venue/db"
      address           = "crowdflow-prod-venue-db.example.us-east-1.rds.amazonaws.com"
      port              = 5432
      security_group_id = "sg-venue-db"
    }
  }

  assert {
    condition     = local.services.venue.environment.DB_URL == "jdbc:postgresql://crowdflow-prod-venue-db.example.us-east-1.rds.amazonaws.com:5432/venue"
    error_message = "venue uses its own RDS database"
  }

  assert {
    condition     = local.services.venue.secrets.DB_PASSWORD == "arn:aws:secretsmanager:us-east-1:123456789012:secret:crowdflow-prod-venue/db:password::"
    error_message = "venue reads its RDS password from Secrets Manager"
  }

  assert {
    condition     = local.services.venue.environment.AUTH_JWKS_URI == "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com/.well-known/jwks.json"
    error_message = "venue must validate tokens with the JWKS of auth"
  }

  assert {
    condition     = local.services.venue.environment.KAFKA_BOOTSTRAP_SERVERS == "kafka.crowdflow.local:9092"
    error_message = "venue must publish to the Kafka broker"
  }

  assert {
    condition     = !contains(keys(local.services.venue.environment), "DB_PASSWORD")
    error_message = "the database password must come from Secrets Manager"
  }
}

run "workspace_outside_tf_sh_is_flagged" {
  command = plan

  # terraform test runs in the "default" workspace: the check must warn about it.
  expect_failures = [check.known_account]
}

run "prod_is_highly_available_and_backed_up" {
  command = plan

  # Tests run in the "default" workspace, which the check rightly flags.
  expect_failures = [check.known_account]

  assert {
    condition     = alltrue([for s in values(local.services) : s.desired_count >= 2 && s.spot == false])
    error_message = "every microservice runs at least two on-demand tasks in Prod"
  }

  assert {
    condition     = alltrue([for db in [module.auth_db, module.venue_db, module.automation_db] : db != null]) && var.db_multi_az && var.db_backup_retention_days >= 7 && var.deletion_protection
    error_message = "Prod databases are Multi-AZ, keep 7 days of backups and are deletion protected"
  }

  assert {
    condition     = aws_secretsmanager_secret.auth.recovery_window_in_days == 7
    error_message = "a deleted Prod secret can be recovered for 7 days"
  }
}

run "api_gateway_is_the_single_entry_point" {
  command = plan

  # Tests run in the "default" workspace, which the check rightly flags.
  expect_failures = [check.known_account]

  assert {
    condition     = output.alb.internal == true
    error_message = "the ALB is internal: only the API Gateway VPC link reaches it"
  }
}

run "prod_is_bigger_than_qa" {
  command = plan

  # Tests run in the "default" workspace, which the check rightly flags.
  expect_failures = [check.known_account]

  assert {
    condition     = alltrue([for s in values(local.services) : s.autoscaling.min >= 2 && s.autoscaling.max >= 6 && s.cpu >= 1024 && s.memory >= 2048])
    error_message = "Prod scales from 2 to 6 tasks of 1 vCPU / 2 GiB (QA: 1-2 tasks of 0.5 vCPU / 1 GiB)"
  }

  assert {
    condition     = length(output.availability_zones) == 3 && var.endpoint_az_count == 3
    error_message = "Prod spreads over three AZs, endpoints included"
  }

  assert {
    condition     = var.bastion_elastic_ip == true && output.instances.bastion.elastic_ip == true
    error_message = "the Prod bastion keeps a fixed Elastic IP"
  }

  assert {
    condition     = var.api_rate_limit >= 10 * 50
    error_message = "the Prod gateway accepts at least ten times the QA rate"
  }

  assert {
    condition     = var.db_instance_class != "db.t3.micro" && var.instance_type != "t3.micro"
    error_message = "Prod databases and instances are bigger than QA's"
  }
}

run "alert_uses_dynamodb_and_reaches_venue_through_the_alb" {
  command = plan

  expect_failures = [check.known_account]

  override_module {
    target = module.alb
    outputs = {
      dns_name          = "crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com"
      security_group_id = "sg-alb"
      listener_arn      = "arn:aws:elasticloadbalancing:us-east-1:123456789012:listener/app/alb/1/2"
      direct_urls = {
        auth         = "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8081"
        venue        = "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8082"
        alert        = "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8084"
        notification = "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8085"
      }
      target_group_arns = {
        web          = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/web/1"
        auth         = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/auth/1"
        venue        = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/venue/1"
        alert        = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/alert/1"
        notification = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/notification/1"
      }
    }
  }

  assert {
    condition     = aws_dynamodb_table.alerts.hash_key == "id" && one([for i in aws_dynamodb_table.alerts.global_secondary_index : i.hash_key]) == "venueId"
    error_message = "alerts are keyed by id with a byVenue index, as DynamoAlertStore expects"
  }

  assert {
    condition     = local.services.alert.environment.VENUE_URL == "http://crowdflow-prod-alb-123.us-east-1.elb.amazonaws.com:8082"
    error_message = "alert reads zone capacities from venue through the internal ALB"
  }

  assert {
    condition     = length(local.services.alert.secrets) == 0 && !contains(keys(local.services.alert.environment), "AWS_ACCESS_KEY_ID")
    error_message = "alert signs its DynamoDB calls with the task role, never with keys"
  }

  assert {
    condition     = contains(keys(local.services.notification.secrets), "DB_PASSWORD") && !contains(keys(local.services.notification.environment), "DB_PASSWORD")
    error_message = "notification gets its database password as an ECS secret"
  }

  assert {
    condition     = alltrue([for s in ["alert", "notification"] : contains(keys(local.services), s)])
    error_message = "alert and notification are deployed as ECS services"
  }
}
