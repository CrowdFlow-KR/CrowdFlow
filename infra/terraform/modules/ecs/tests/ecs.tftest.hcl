# terraform init -backend=false && terraform test   (providers mocked: no AWS credentials needed)

mock_provider "aws" {
}

variables {
  name                  = "crowdflow-test"
  vpc_id                = "vpc-123"
  subnet_ids            = ["subnet-a", "subnet-b"]
  alb_security_group_id = "sg-alb"
  task_role_arn         = "arn:aws:iam::123456789012:role/LabRole"

  services = {
    auth = {
      image                      = "123456789012.dkr.ecr.us-east-1.amazonaws.com/crowdflow/auth:abc"
      container_port             = 8081
      target_group_arn           = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/auth/1"
      environment                = { DB_USER = "crowdflow" }
      secrets                    = { DB_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:db:password::" }
      health_check_grace_seconds = 120
    }
  }
}

run "secrets_are_injected_by_ecs_not_written_in_the_task" {
  command = plan

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this["auth"].container_definitions)[0].secrets[0].valueFrom == "arn:aws:secretsmanager:us-east-1:123456789012:secret:db:password::"
    error_message = "secrets must be passed as valueFrom references"
  }

  assert {
    condition     = !strcontains(aws_ecs_task_definition.this["auth"].container_definitions, "DB_PASSWORD\",\"value\"")
    error_message = "a secret must never appear as a plain environment value"
  }
}

run "services_are_tagged_and_self_healing" {
  command = plan

  assert {
    condition     = aws_ecs_service.this["auth"].tags["Service"] == "auth" && aws_ecs_task_definition.this["auth"].tags["Service"] == "auth"
    error_message = "every service carries the Service tag (cost and filtering per service)"
  }

  assert {
    condition     = aws_ecs_service.this["auth"].deployment_circuit_breaker[0].rollback == true
    error_message = "a broken deployment must roll back"
  }

  assert {
    condition     = aws_ecs_service.this["auth"].health_check_grace_period_seconds == 120
    error_message = "the grace period gives Spring Boot time to start"
  }
}

run "tasks_only_accept_traffic_from_the_alb" {
  command = plan

  assert {
    condition     = aws_vpc_security_group_ingress_rule.from_alb["auth"].referenced_security_group_id == "sg-alb" && aws_vpc_security_group_ingress_rule.from_alb["auth"].from_port == 8081
    error_message = "tasks are reachable only from the ALB, on their own port"
  }
}

run "tasks_have_no_public_ip_by_default" {
  command = plan

  assert {
    condition     = aws_ecs_service.this["auth"].network_configuration[0].assign_public_ip == false
    error_message = "tasks run in private subnets without a public IP"
  }
}

run "services_scale_on_cpu" {
  command = plan

  variables {
    services = {
      auth = {
        image            = "123456789012.dkr.ecr.us-east-1.amazonaws.com/crowdflow/auth:abc"
        container_port   = 8081
        target_group_arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/auth/1"
        desired_count    = 2
        autoscaling      = { min = 2, max = 6 }
      }
      venue = {
        image            = "123456789012.dkr.ecr.us-east-1.amazonaws.com/crowdflow/venue:abc"
        container_port   = 8082
        target_group_arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/venue/1"
      }
    }
  }

  assert {
    condition     = keys(aws_appautoscaling_target.this) == ["auth"]
    error_message = "only services that declare autoscaling get a scalable target"
  }

  assert {
    condition     = aws_appautoscaling_target.this["auth"].min_capacity == 2 && aws_appautoscaling_target.this["auth"].max_capacity == 6
    error_message = "the scalable target uses the declared range"
  }

  assert {
    condition     = aws_appautoscaling_policy.cpu["auth"].target_tracking_scaling_policy_configuration[0].target_value == 60
    error_message = "the default CPU target is 60%"
  }
}

run "desired_count_must_fit_the_scaling_range" {
  command = plan

  variables {
    services = {
      auth = {
        image            = "123456789012.dkr.ecr.us-east-1.amazonaws.com/crowdflow/auth:abc"
        container_port   = 8081
        target_group_arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/auth/1"
        desired_count    = 1
        autoscaling      = { min = 2, max = 4 }
      }
    }
  }

  expect_failures = [var.services]
}
