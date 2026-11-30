# Hub-and-Spoke: every VPC (hub and spokes) attaches to one Transit Gateway.
# Attachments use the default TGW route table, so routes propagate automatically
# and each VPC can reach the others only through the TGW.

resource "aws_ec2_transit_gateway" "this" {
  description                     = "${var.name} hub-and-spoke"
  default_route_table_association = "enable"
  default_route_table_propagation = "enable"
  dns_support                     = "enable"

  tags = { Name = "${var.name}-tgw" }
}

resource "aws_ec2_transit_gateway_vpc_attachment" "this" {
  for_each = var.vpcs

  transit_gateway_id = aws_ec2_transit_gateway.this.id
  vpc_id             = each.value.vpc_id
  subnet_ids         = each.value.subnet_ids

  tags = { Name = "${var.name}-tgw-${each.key}" }
}

locals {
  # One route per (source VPC, route table, destination VPC), skipping the VPC itself.
  # Keys only use names and indexes so they are known at plan time.
  routes = merge([
    for src_name, src in var.vpcs : merge([
      for rt_index in range(length(src.route_table_ids)) : {
        for dst_name, dst in var.vpcs :
        "${src_name}-${rt_index}-to-${dst_name}" => {
          route_table_id = src.route_table_ids[rt_index]
          cidr           = dst.cidr
          attachment     = src_name
        } if dst_name != src_name
      }
    ]...)
  ]...)
}

resource "aws_route" "to_tgw" {
  for_each = local.routes

  route_table_id         = each.value.route_table_id
  destination_cidr_block = each.value.cidr
  transit_gateway_id     = aws_ec2_transit_gateway.this.id

  # The route is only valid once the VPC is attached.
  depends_on = [aws_ec2_transit_gateway_vpc_attachment.this]
}
