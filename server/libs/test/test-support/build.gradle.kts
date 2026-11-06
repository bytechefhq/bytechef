dependencies {
    implementation("com.fasterxml.jackson.core:jackson-annotations")
    implementation("org.apache.commons:commons-lang3")
    implementation("org.assertj:assertj-core")
    implementation("org.junit.jupiter:junit-jupiter")
    implementation(libs.org.json)
    implementation("org.skyscreamer:jsonassert")
    implementation("org.springframework.boot:spring-boot")
    implementation("org.springframework.boot:spring-boot-jackson")
    implementation(project(":sdks:backend:java:component-api"))
    implementation(project(":server:libs:config:jackson-config"))
    implementation(project(":server:libs:core:commons:commons-util"))
}
