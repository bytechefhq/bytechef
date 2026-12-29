plugins {
    id("com.bytechef.grpc-proto-conventions")
}

dependencies {
    api(project(":server:ee:libs:embedded:embedded-configuration:embedded-configuration-remote-grpc-proto"))
}
