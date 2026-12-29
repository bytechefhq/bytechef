plugins {
    id("com.bytechef.grpc-proto-conventions")
}

dependencies {
    api(project(":server:ee:libs:platform:platform-configuration:platform-configuration-remote-grpc-proto"))
}
