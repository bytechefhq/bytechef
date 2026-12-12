version="1.0"

dependencies {
    implementation("org.slf4j:slf4j-api")
    implementation(project(":server:libs:modules:components:messaging-commons"))

    testImplementation(project(":server:libs:core:commons:commons-util"))
}
