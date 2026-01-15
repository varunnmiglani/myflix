terraform {
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = "ap-south-1"  # Matches your default region
}

variable "app_name" {
  default = "myflix"
}

variable "environment" {
  default = "uat"
}
