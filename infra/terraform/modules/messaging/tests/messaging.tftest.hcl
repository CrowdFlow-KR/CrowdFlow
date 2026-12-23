# terraform init -backend=false && terraform test   (providers mocked: no AWS credentials needed)

mock_provider "aws" {
  mock_resource "aws_lb" {
    defaults = {
      dns_name = "crowdflow-test-kafka-123.elb.us-east-1.amazonaws.com"
      arn      = "arn:aws:elasticloadbalancing:us-east-1:123456789012:loadbalancer/net/crowdflow-test-kafka/1"
    }
  }
  mock_resource "aws_lb_target_group" {
    defaults = {
      arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/crowdflow-test-kafka/1"
    }
  }
}

variables {
  name                       = "crowdflow-test"
  vpc_id                     = "vpc-123"
  subnet_ids                 = ["subnet-a", "subnet-b"]
  lb_subnet_ids              = ["subnet-c", "subnet-d"]
  cluster_arn                = "arn:aws:ecs:us-east-1:123456789012:cluster/crowdflow-test-cluster"
  execution_role_arn         = "arn:aws:iam::123456789012:role/LabRole"
  allowed_security_group_ids = { ecs = "sg-ecs" }
}

run "clients_reach_the_broker_through_the_internal_nlb" {
  command = apply # the NLB DNS name only exists after apply (mocked here)

  assert {
    condition     = output.bootstrap_brokers == "crowdflow-test-kafka-123.elb.us-east-1.amazonaws.com:9092"
    error_message = "bootstrap address must be the NLB DNS name"
  }

  assert {
    condition = contains(
      jsondecode(aws_ecs_task_definition.kafka.container_definitions)[0].environment,
      { name = "KAFKA_ADVERTISED_LISTENERS", value = "PLAINTEXT://crowdflow-test-kafka-123.elb.us-east-1.amazonaws.com:9092" }
    )
    error_message = "the broker must advertise the same DNS name clients use"
  }
}

run "broker_is_on_demand_and_never_doubled" {
  command = plan

  assert {
    condition     = one(aws_ecs_service.kafka.capacity_provider_strategy).capacity_provider == "FARGATE"
    error_message = "a Spot interruption would drop the broker"
  }

  assert {
    condition     = aws_ecs_service.kafka.deployment_maximum_percent == 100
    error_message = "two brokers with the same node id must never run at once"
  }
}

run "only_the_allowed_clients_reach_port_9092" {
  command = plan

  assert {
    condition     = aws_vpc_security_group_ingress_rule.clients["ecs"].referenced_security_group_id == "sg-ecs" && aws_vpc_security_group_ingress_rule.clients["ecs"].from_port == 9092
    error_message = "Kafka must only accept the ECS tasks"
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.clients) == 1
    error_message = "no other ingress rules"
  }

  assert {
    condition     = aws_lb.kafka.internal && aws_lb.kafka.load_balancer_type == "network"
    error_message = "Kafka must never be exposed to the internet"
  }
}
