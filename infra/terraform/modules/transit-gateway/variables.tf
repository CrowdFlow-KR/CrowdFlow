variable "name" {
  description = "Prefix for resource names"
  type        = string
}

variable "vpcs" {
  description = "VPCs to connect (hub and spokes), keyed by a short name such as hub or qa"
  type = map(object({
    vpc_id          = string
    cidr            = string
    subnet_ids      = list(string) # one subnet per AZ for the attachment
    route_table_ids = list(string) # route tables that get routes to the other VPCs
  }))
}
