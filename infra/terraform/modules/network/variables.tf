variable "name" {
  description = "Prefix for resource names"
  type        = string
}

variable "vpc_cidr" {
  description = "VPC CIDR block (a /16 is expected)"
  type        = string
}

variable "az_count" {
  description = "Number of availability zones (the ALB needs at least 2)"
  type        = number
  default     = 2
}
