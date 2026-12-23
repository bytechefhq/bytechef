version = "1.0"

dependencies {
    implementation(project(":server:libs:modules:components:microsoft:microsoft-commons"))
    implementation(project(":server:libs:modules:components:messaging-commons"))

    testImplementation(project(":server:libs:core:commons:commons-util"))
}
