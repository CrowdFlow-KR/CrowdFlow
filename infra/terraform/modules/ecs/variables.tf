variable "name" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Public subnets for the tasks (they get a public IP because there is no NAT Gateway)"
  type        = list(string)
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
  }))
}
