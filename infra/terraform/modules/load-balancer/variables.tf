variable "name" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "vpc_cidr" {
  type = string
}

variable "public_subnet_ids" {
  description = "At least two public subnets in different AZs"
  type        = list(string)
}

variable "targets" {
  description = "Target groups keyed by short name. target_type is instance (EC2) or ip (Fargate)."
  type = map(object({
    port          = number
    target_type   = string
    health_path   = optional(string, "/")
    path_patterns = optional(list(string), [])
    priority      = optional(number)
  }))
}

variable "default_target" {
  description = "Key of the target that receives requests no path rule matches"
  type        = string
}
