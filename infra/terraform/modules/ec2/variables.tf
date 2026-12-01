variable "name" {
  description = "Instance name, following crowdflow-<env>-<service>"
  type        = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_id" {
  type = string
}

variable "instance_type" {
  type    = string
  default = "t3.micro"
}

variable "key_name" {
  description = "Existing AWS key pair (in Learner Lab: vockey)"
  type        = string
}

variable "iam_instance_profile" {
  description = "Instance profile (in Learner Lab: LabInstanceProfile). null = none"
  type        = string
  default     = null
}

variable "volume_size" {
  type    = number
  default = 20
}

variable "ingress_rules" {
  description = "TCP ingress rules keyed by description. Set either cidr or source_security_group_id."
  type = map(object({
    port                     = number
    cidr                     = optional(string)
    source_security_group_id = optional(string)
  }))
  default = {}
}

variable "app_image" {
  description = "Container image of the app placed behind the Nginx reverse proxy"
  type        = string
}

variable "app_args" {
  description = "Arguments passed to the app container"
  type        = string
  default     = ""
}

variable "app_port" {
  description = "Port the app container listens on inside the Docker network"
  type        = number
}

variable "ecr_registry" {
  description = "Private ECR registry (<account>.dkr.ecr.<region>.amazonaws.com) to pull app_image from, using the instance role. Empty for public images"
  type        = string
  default     = ""
}
