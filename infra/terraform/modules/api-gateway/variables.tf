variable "name" {
  type = string
}

variable "alb_dns_name" {
  description = "Public DNS of the ALB that receives the default route"
  type        = string
}

variable "lambda_routes" {
  description = "Routes served by Lambda, keyed by route key (e.g. \"GET /lambda/status\")"
  type = map(object({
    function_name = string
    invoke_arn    = string
  }))
  default = {}
}
