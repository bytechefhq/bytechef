version="1.0"

dependencies {
    implementation(libs.commons.text)
    implementation("org.slf4j:slf4j-api")
    implementation(project(":server:libs:modules:components:messaging-commons"))
    implementation(project(":server:libs:platform:platform-bot-framework"))
}
