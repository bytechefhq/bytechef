dependencies {
    compileOnly("com.github.spotbugs:spotbugs-annotations")

    implementation("org.jspecify:jspecify")
    implementation("org.slf4j:slf4j-api")

    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation(project(":server:libs:test:test-support"))
}
