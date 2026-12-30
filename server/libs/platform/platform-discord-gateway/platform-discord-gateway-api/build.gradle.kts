dependencies {
    api("org.jspecify:jspecify")
    api(project(":server:libs:core:exception:exception-api"))
    api(project(":server:libs:core:message:message-api"))
    api(project(":server:libs:core:message:message-event:message-event-api"))
    api(project(":server:libs:platform:platform-api"))

    implementation(project(":server:libs:core:commons:commons-util"))
}
