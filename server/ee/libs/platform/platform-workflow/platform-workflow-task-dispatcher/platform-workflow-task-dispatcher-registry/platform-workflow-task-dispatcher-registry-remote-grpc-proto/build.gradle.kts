plugins {
    id("com.bytechef.grpc-proto-conventions")
}

dependencies {
    api(project(":server:ee:libs:platform:platform-component:platform-component-remote-grpc-proto"))
}
