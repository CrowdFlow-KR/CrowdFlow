variable "name" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Subnets for the tasks: private (with VPC endpoints) or public with assign_public_ip"
  type        = list(string)
}

variable "assign_public_ip" {
  description = "Give each task a public IP (only for public subnets without VPC endpoints)"
  type        = bool
  default     = false
}

variable "alb_security_group_id" {
  type = string
}

variable "task_role_arn" {
  description = "Role for task execution and the task itself (in Learner Lab: LabRole)"
  type        = string
}

variable "services" {
  description = "Fargate services keyed by name"
  type = map(object({
    image            = string
    container_port   = number
    target_group_arn = string
    command          = optional(list(string))
    cpu              = optional(number, 256)
    memory           = optional(number, 512)
    desired_count    = optional(number, 1)
    environment      = optional(map(string), {})
    # Environment variable name -> Secrets Manager ARN (optionally "arn:json-key::" for one JSON field)
    secrets                    = optional(map(string), {})
    health_check_grace_seconds = optional(number, 0)
    spot                       = optional(bool, true)
    # Target tracking on CPU; desired_count is the starting size and must be within min..max.
    autoscaling = optional(object({
      min        = number
      max        = number
      cpu_target = optional(number, 60)
    }))
  }))

  validation {
    # Terraform does not short-circuit "||", hence the conditional.
    condition = alltrue([for service in var.services :
    service.autoscaling == null ? true : service.autoscaling.min <= service.desired_count && service.desired_count <= service.autoscaling.max])
    error_message = "desired_count must be within autoscaling.min and autoscaling.max."
  }
}

variable "region" {
  description = "Region of the CloudWatch log groups"
  type        = string
  default     = "us-east-1"
}
