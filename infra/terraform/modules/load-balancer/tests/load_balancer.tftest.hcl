# terraform init -backend=false && terraform test   (providers mocked: no AWS credentials needed)

mock_provider "aws" {
  mock_resource "aws_lb_target_group" {
    defaults = { arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/mock/1" }
  }
}

variables {
  name           = "crowdflow-test"
  vpc_id         = "vpc-123"
  vpc_cidr       = "10.11.0.0/16"
  subnet_ids     = ["subnet-private-a", "subnet-private-b"]
  default_target = "web"

  targets = {
    web = {
      port        = 80
      target_type = "instance"
    }
    auth = {
      port          = 8081
      target_type   = "ip"
      health_path   = "/actuator/health/readiness"
      path_patterns = ["/api/auth/*"]
      priority      = 10
      direct_port   = true
    }
  }
}

run "internal_alb_only_accepts_traffic_from_the_vpc" {
  command = plan

  assert {
    condition     = aws_lb.this.internal == true
    error_message = "the ALB is internal by default: API Gateway is the single public entry point"
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.http.cidr_ipv4 == "10.11.0.0/16"
    error_message = "an internal ALB accepts HTTP only from inside the VPC"
  }
}

run "public_alb_is_still_possible" {
  command = plan

  variables {
    internal = false
  }

  assert {
    condition     = aws_lb.this.internal == false && aws_vpc_security_group_ingress_rule.http.cidr_ipv4 == "0.0.0.0/0"
    error_message = "with internal = false the ALB is reachable over its public DNS"
  }
}

run "each_service_has_a_path_rule" {
  command = plan

  assert {
    condition     = keys(aws_lb_listener_rule.path) == ["auth"]
    error_message = "only targets with path patterns get a listener rule"
  }

  assert {
    condition     = aws_lb_target_group.this["auth"].health_check[0].path == "/actuator/health/readiness"
    error_message = "the service target group checks the readiness probe"
  }
}

run "monitoring_listener_stays_inside_the_vpc" {
  command = plan

  assert {
    condition     = keys(aws_lb_listener.direct) == ["auth"] && aws_lb_listener.direct["auth"].port == 8081
    error_message = "a service with direct_port gets a listener on its own port"
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.direct["auth"].cidr_ipv4 == "10.11.0.0/16"
    error_message = "the monitoring listener only accepts traffic from the VPC"
  }
}
