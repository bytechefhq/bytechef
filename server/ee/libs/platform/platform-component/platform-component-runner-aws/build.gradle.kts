dependencies {
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("software.amazon.awssdk:apache-client")
    implementation("software.amazon.awssdk:ec2")
    implementation("software.amazon.awssdk:lambdamicrovms")
    implementation("software.amazon.awssdk:s3")
    implementation(project(":server:ee:libs:platform:platform-component:platform-component-runner-aws-batch"))
    implementation(project(":server:ee:libs:platform:platform-component:platform-component-runner-virtual-machine"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-component:platform-component-runner:platform-component-runner-api"))

    testImplementation("org.testcontainers:testcontainers")
    testImplementation("org.testcontainers:testcontainers-localstack")
    testImplementation(project(":server:libs:platform:platform-component:platform-component-api"))
    testImplementation(project(":server:libs:test:test-support"))
}
