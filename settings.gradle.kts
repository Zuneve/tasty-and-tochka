rootProject.name = "tasty-and-tochka"

include("catalog", "ordering", "contracts", "http-common", "integration-tests")
project(":integration-tests").projectDir = file("app")
