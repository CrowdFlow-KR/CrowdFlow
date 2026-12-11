variable "name" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "vpc_cidr" {
  type = string
}

variable "subnet_ids" {
  description = "At least two subnets in different AZs: private for an internal ALB, public otherwise"
  type        = list(string)
}

variable "internal" {
  description = "Internal ALB reached only through the API Gateway VPC link (single entry point)"
  type        = bool
  default     = true
}

variable "targets" {
  description = "Target groups keyed by short name. target_type is instance (EC2) or ip (Fargate)."
  type = map(object({
    port          = number
    target_type   = string
    health_path   = optional(string, "/")
    path_patterns = optional(list(string), [])
    priority      = optional(number)
    # Extra listener on the target's port, reachable from the VPC only (health checks, metrics)
    direct_port = optional(bool, false)
  }))
}

variable "default_target" {
  description = "Key of the target that receives requests no path rule matches"
  type        = string
}
