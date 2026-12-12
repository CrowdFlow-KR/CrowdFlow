variable "prefix" {
  description = "Repository namespace, e.g. crowdflow -> crowdflow/<service>"
  type        = string
}

variable "services" {
  description = "One repository per microservice"
  type        = list(string)
}

variable "images_to_keep" {
  type    = number
  default = 10
}

variable "force_delete" {
  description = "Delete repositories even if they contain images (true in Learner Lab so destroy never gets stuck)"
  type        = bool
  default     = true
}
