variable "name" {
  description = "Application and environment name"
  type        = string
}

variable "description" {
  type    = string
  default = ""
}

variable "files" {
  description = "Source bundle: path inside the zip -> file content. Must contain docker-compose.yml"
  type        = map(string)

  validation {
    condition     = contains(keys(var.files), "docker-compose.yml")
    error_message = "The bundle needs a docker-compose.yml at its root."
  }
}

variable "environment" {
  description = "Environment properties, available in docker-compose.yml as $${NAME}"
  type        = map(string)
  default     = {}
  sensitive   = true
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Public subnets (the instance pulls images without a NAT Gateway)"
  type        = list(string)
}

variable "instance_type" {
  type    = string
  default = "t3.small"
}

variable "instance_profile" {
  description = "Instance profile name (LabInstanceProfile in the Learner Lab)"
  type        = string
}

variable "service_role_arn" {
  description = "Role Beanstalk uses to manage the environment (LabRole in the Learner Lab)"
  type        = string
}
