variable "name" {
  description = "Prefix for resource names"
  type        = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Subnets for the broker task"
  type        = list(string)
}

variable "lb_subnet_ids" {
  description = "Private subnets for the internal load balancer (one per AZ)"
  type        = list(string)
}

variable "assign_public_ip" {
  description = "Needed in public subnets without a NAT Gateway, to pull the image"
  type        = bool
  default     = true
}

variable "allowed_security_group_ids" {
  description = "Client security groups, keyed by a label"
  type        = map(string)
}

variable "cluster_arn" {
  description = "ECS cluster that runs the broker"
  type        = string
}

variable "execution_role_arn" {
  description = "Role ECS uses to pull the image and write logs (LabRole in the Learner Lab)"
  type        = string
}

variable "region" {
  type    = string
  default = "us-east-1"
}

variable "image" {
  description = "Same image as docker compose, so QA behaves like local"
  type        = string
  default     = "apache/kafka:3.8.0"
}

variable "cpu" {
  type    = number
  default = 512
}

variable "memory" {
  type    = number
  default = 1024
}

variable "retention_hours" {
  type    = number
  default = 72
}
