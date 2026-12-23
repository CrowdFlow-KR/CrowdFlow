variable "name" {
  description = "Function name"
  type        = string
}

variable "source_dir" {
  description = "Folder with the function code; it is zipped on plan"
  type        = string
}

variable "role_arn" {
  description = "Execution role (in Learner Lab: LabRole)"
  type        = string
}

variable "runtime" {
  type    = string
  default = "nodejs20.x"
}

variable "handler" {
  type    = string
  default = "index.handler"
}

variable "memory_size" {
  type    = number
  default = 128
}

variable "timeout" {
  description = "Seconds before the invocation is stopped"
  type        = number
  default     = 5
}

variable "environment" {
  type    = map(string)
  default = {}
}
