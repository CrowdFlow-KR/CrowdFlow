variable "region" {
  type    = string
  default = "us-east-1"
}

variable "aws_account_id" {
  description = "12-digit AWS account ID the credentials must belong to. Set as TF_VAR_aws_account_id in accounts/<account>.env"
  type        = string
  default     = ""
}

variable "instance_type" {
  type    = string
  default = "t3.micro"
}

variable "key_name" {
  type    = string
  default = "vockey"
}

variable "iam_instance_profile" {
  type    = string
  default = "LabInstanceProfile"
}

variable "ssh_allowed_cidrs" {
  description = "Networks allowed to SSH into the bastion. Prefer only yours, e.g. [\"x.x.x.x/32\"]"
  type        = list(string)
  default     = ["0.0.0.0/0"]
}

variable "image_tag" {
  description = "Tag of the service images in ECR (the git commit SHA pushed by push-images.sh or release.yml)"
  type        = string
  default     = "latest-build"
}

variable "admin_email" {
  description = "Email of the first Super Admin created by auth (its password is generated and kept in Secrets Manager)"
  type        = string
  default     = "admin@crowdflow.qa"
}

variable "cors_allowed_origins" {
  description = "Origins of the web, desktop and mobile apps allowed to call the APIs"
  type        = list(string)
  default     = ["http://localhost:5173", "http://localhost:4173", "app://crowdflow", "https://localhost", "capacitor://localhost"]
}


variable "web_image_tag" {
  description = "Tag of crowdflow/web in ECR (built from apps/web by push-images.sh)"
  type        = string
  default     = "latest-build"
}

# --- QA sizing: smaller and cheaper than Prod on purpose (see docs/COSTS.md) ---
variable "private_entry" {
  description = "Internal ALB behind an API Gateway VPC link (single entry point). false = public ALB, only as a fallback"
  type        = bool
  default     = true
}

variable "az_count" {
  description = "Availability zones of the workload VPC (the ALB and RDS need 2)"
  type        = number
  default     = 2
}

variable "endpoint_az_count" {
  description = "AZs that get VPC endpoint interfaces. QA: 1 (each endpoint is billed per AZ and hour)"
  type        = number
  default     = 1
}

variable "service_cpu" {
  description = "Fargate CPU units per task"
  type        = number
  default     = 512
}

variable "service_memory" {
  description = "Fargate memory per task (MiB)"
  type        = number
  default     = 1024
}

variable "service_autoscaling" {
  description = "Task range per microservice. QA: 1-2, so the load test shows where it saturates"
  type = object({
    min        = number
    max        = number
    cpu_target = optional(number, 60)
  })
  default = { min = 1, max = 2, cpu_target = 70 }
}

variable "bastion_instance_type" {
  type    = string
  default = "t3.micro"
}

variable "bastion_elastic_ip" {
  description = "QA: no Elastic IP, the bastion keeps the instance's public IP"
  type        = bool
  default     = false
}

variable "api_rate_limit" {
  description = "API Gateway steady requests per second. QA: low on purpose, the load test shows it saturating"
  type        = number
  default     = 50
}

variable "api_burst_limit" {
  type    = number
  default = 100
}
