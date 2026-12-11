variable "name" {
  type = string
}

variable "alb_dns_name" {
  description = "Public DNS of the ALB that receives the default route (only used without vpc_link)"
  type        = string
  default     = null
}

variable "vpc_link" {
  description = "Reach an internal ALB through a VPC link: its HTTP listener and the subnets for the link. null = public ALB"
  type = object({
    vpc_id       = string
    vpc_cidr     = string
    subnet_ids   = list(string)
    listener_arn = string
  })
  default = null
}

variable "lambda_routes" {
  description = "Routes served by Lambda, keyed by route key (e.g. \"GET /lambda/status\")"
  type = map(object({
    function_name = string
    invoke_arn    = string
  }))
  default = {}
}

variable "throttling_rate_limit" {
  description = "Steady requests per second accepted by the API (QA 50, Prod 1000)"
  type        = number
  default     = 50
}

variable "throttling_burst_limit" {
  description = "Requests accepted in a burst above the steady rate"
  type        = number
  default     = 100
}
