# Kafka (KRaft, single broker) as an ECS Fargate service. Amazon MSK is not allowed in the
# Learner Lab (AccessDenied), so the broker runs in a container, as in docker compose.
# Services reach it through an internal Network Load Balancer, whose DNS name is stable and is
# also the address the broker advertises (Cloud Map is not allowed in the Learner Lab).
#
# Storage is the task's ephemeral disk: a restart loses the topics' contents. That is acceptable
# in QA because venue keeps every event in its outbox table (ADR-2) and topics are created again
# on first use. Prod should use MSK where it is allowed.

locals {
  host = aws_lb.kafka.dns_name
}

resource "aws_security_group" "this" {
  name        = "${var.name}-kafka-sg"
  description = "Kafka broker only from the allowed security groups"
  vpc_id      = var.vpc_id

  tags = { Name = "${var.name}-kafka-sg" }
}

resource "aws_security_group" "nlb" {
  name        = "${var.name}-kafka-nlb-sg"
  description = "Kafka load balancer only from the allowed security groups"
  vpc_id      = var.vpc_id

  tags = { Name = "${var.name}-kafka-nlb-sg" }
}

resource "aws_vpc_security_group_ingress_rule" "clients" {
  for_each = var.allowed_security_group_ids

  security_group_id            = aws_security_group.nlb.id
  description                  = "Kafka from ${each.key}"
  ip_protocol                  = "tcp"
  from_port                    = 9092
  to_port                      = 9092
  referenced_security_group_id = each.value
}

resource "aws_vpc_security_group_egress_rule" "nlb_to_broker" {
  security_group_id            = aws_security_group.nlb.id
  description                  = "Forward to the broker"
  ip_protocol                  = "tcp"
  from_port                    = 9092
  to_port                      = 9092
  referenced_security_group_id = aws_security_group.this.id
}

resource "aws_vpc_security_group_ingress_rule" "from_nlb" {
  security_group_id            = aws_security_group.this.id
  description                  = "Kafka from its load balancer"
  ip_protocol                  = "tcp"
  from_port                    = 9092
  to_port                      = 9092
  referenced_security_group_id = aws_security_group.nlb.id
}

resource "aws_vpc_security_group_egress_rule" "all" {
  security_group_id = aws_security_group.this.id
  description       = "Image pull"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

resource "aws_lb" "kafka" {
  name               = "${var.name}-kafka"
  internal           = true
  load_balancer_type = "network"
  subnets            = var.lb_subnet_ids
  security_groups    = [aws_security_group.nlb.id]

  tags = { Name = "${var.name}-kafka" }
}

resource "aws_lb_target_group" "kafka" {
  name        = "${var.name}-kafka"
  port        = 9092
  protocol    = "TCP"
  target_type = "ip"
  vpc_id      = var.vpc_id

  # Kafka connections are long-lived: drain fast on redeploy, the client reconnects.
  deregistration_delay = 10

  health_check {
    protocol            = "TCP"
    interval            = 10
    healthy_threshold   = 2
    unhealthy_threshold = 2
  }
}

resource "aws_lb_listener" "kafka" {
  load_balancer_arn = aws_lb.kafka.arn
  port              = 9092
  protocol          = "TCP"

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.kafka.arn
  }
}

resource "aws_cloudwatch_log_group" "this" {
  name              = "/ecs/${var.name}/kafka"
  retention_in_days = 7
}

resource "aws_ecs_task_definition" "kafka" {
  family                   = "${var.name}-kafka"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.cpu
  memory                   = var.memory
  execution_role_arn       = var.execution_role_arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([{
    name         = "kafka"
    image        = var.image
    essential    = true
    portMappings = [{ containerPort = 9092, protocol = "tcp" }]
    environment = [for key, value in {
      KAFKA_NODE_ID                                  = "1"
      KAFKA_PROCESS_ROLES                            = "broker,controller"
      KAFKA_LISTENERS                                = "PLAINTEXT://:9092,CONTROLLER://localhost:9093"
      KAFKA_ADVERTISED_LISTENERS                     = "PLAINTEXT://${local.host}:9092"
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP           = "PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT"
      KAFKA_CONTROLLER_LISTENER_NAMES                = "CONTROLLER"
      KAFKA_CONTROLLER_QUORUM_VOTERS                 = "1@localhost:9093"
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR         = "1"
      KAFKA_NUM_PARTITIONS                           = "3"
      KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR = "1"
      KAFKA_TRANSACTION_STATE_LOG_MIN_ISR            = "1"
      KAFKA_AUTO_CREATE_TOPICS_ENABLE                = "true" # topics come back after a restart
      KAFKA_LOG_RETENTION_HOURS                      = tostring(var.retention_hours)
      KAFKA_HEAP_OPTS                                = "-Xms512m -Xmx512m"
    } : { name = key, value = value }]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.this.name
        awslogs-region        = var.region
        awslogs-stream-prefix = "kafka"
      }
    }
  }])

  tags = { Service = "kafka" }
}

resource "aws_ecs_service" "kafka" {
  name            = "kafka"
  cluster         = var.cluster_arn
  task_definition = aws_ecs_task_definition.kafka.arn
  desired_count   = 1

  # On-demand Fargate: a Spot interruption would drop the broker and its data.
  capacity_provider_strategy {
    capacity_provider = "FARGATE"
    weight            = 1
  }

  # One broker: stop the old task before starting the new one (no two brokers with node id 1).
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100

  propagate_tags = "SERVICE"
  tags           = { Service = "kafka" }

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = [aws_security_group.this.id]
    assign_public_ip = var.assign_public_ip
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.kafka.arn
    container_name   = "kafka"
    container_port   = 9092
  }

  depends_on = [aws_lb_listener.kafka]
}
