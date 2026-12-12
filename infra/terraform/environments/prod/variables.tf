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
  description = "EC2 of the web server. Prod: t3.medium (QA: t3.micro)"
  type        = string
  default     = "t3.medium"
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
  default     = "admin@crowdflow.prod"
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

# --- Prod hardening (requirements: high availability and automatic database backups) ---
variable "service_desired_count" {
  description = "Tasks per microservice. Two tasks spread over two AZs keep the API up if one fails"
  type        = number
  default     = 2

  validation {
    condition     = var.service_desired_count >= 2
    error_message = "Prod runs at least two tasks per service."
  }
}

variable "service_spot" {
  description = "Run the microservices on Fargate Spot. Prod uses on-demand so tasks are not reclaimed"
  type        = bool
  default     = false
}

variable "db_multi_az" {
  description = "RDS standby in a second AZ"
  type        = bool
  default     = true
}

variable "db_backup_retention_days" {
  description = "Days of automated RDS backups"
  type        = number
  default     = 7
}

variable "deletion_protection" {
  description = "Protects the databases (final snapshot) and keeps deleted secrets for 7 days. Set false only to tear down a lab"
  type        = bool
  default     = true
}

# --- Prod sizing: bigger than QA on purpose (see docs/COSTS.md) ---
variable "private_entry" {
  description = "Internal ALB behind an API Gateway VPC link (single entry point). false = public ALB, only as a fallback"
  type        = bool
  default     = true
}

variable "az_count" {
  description = "Availability zones of the workload VPC. Prod: 3"
  type        = number
  default     = 3
}

variable "endpoint_az_count" {
  description = "AZs that get VPC endpoint interfaces. Prod: every AZ, so losing one AZ does not stop image pulls"
  type        = number
  default     = 3
}

variable "service_cpu" {
  description = "Fargate CPU units per task (QA: 512)"
  type        = number
  default     = 1024
}

variable "service_memory" {
  description = "Fargate memory per task in MiB (QA: 1024)"
  type        = number
  default     = 2048
}

variable "service_autoscaling" {
  description = "Task range per microservice. Prod: 2-6 (QA: 1-2)"
  type = object({
    min        = number
    max        = number
    cpu_target = optional(number, 60)
  })
  default = { min = 2, max = 6, cpu_target = 60 }
}

variable "db_instance_class" {
  description = "RDS class. Prod: db.t3.small (QA: db.t3.micro)"
  type        = string
  default     = "db.t3.small"
}

variable "n8n_instance_type" {
  description = "Elastic Beanstalk instance of n8n (QA: t3.small)"
  type        = string
  default     = "t3.medium"
}

variable "bastion_instance_type" {
  type    = string
  default = "t3.small"
}

variable "bastion_elastic_ip" {
  description = "Prod: fixed Elastic IP that admins whitelist"
  type        = bool
  default     = true
}

variable "api_rate_limit" {
  description = "API Gateway steady requests per second. Prod: holds the 100,000-request test at 400 req/s with room for peaks"
  type        = number
  default     = 1000
}

variable "api_burst_limit" {
  type    = number
  default = 2000
}
