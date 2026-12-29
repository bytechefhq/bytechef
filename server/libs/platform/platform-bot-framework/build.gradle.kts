dependencies {
    implementation("org.slf4j:slf4j-api")
    implementation(libs.jjwt.api)
    implementation(project(":server:libs:core:commons:commons-util"))

    runtimeOnly(libs.jjwt.impl)
    runtimeOnly(libs.jjwt.jackson)

    testImplementation(project(":server:libs:test:test-support"))
}
