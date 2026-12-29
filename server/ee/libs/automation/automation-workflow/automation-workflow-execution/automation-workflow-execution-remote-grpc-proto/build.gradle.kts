plugins {
    id("com.bytechef.grpc-proto-conventions")
}

dependencies {
    api(project(":server:ee:libs:automation:automation-configuration:automation-configuration-remote-grpc-proto"))
}
