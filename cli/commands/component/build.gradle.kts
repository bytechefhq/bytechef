plugins {
    id("org.graalvm.buildtools.native")
}

evaluationDependsOn(":cli:cli-app")

graalvmNative {
    binaries {
        named("test") {
            val cliApp = project(":cli:cli-app")

            classpath.from(cliApp.the<SourceSetContainer>()["aot"].output)
            classpath.from(files(cliApp.layout.buildDirectory.dir("generated/aotClasses")).builtBy(cliApp.tasks.named("processAot")))
        }
    }

    metadataRepository {
        enabled = true
    }

    testSupport = true
}

configurations.configureEach {
    exclude(group = "org.springframework.boot", module = "spring-boot-test")
    exclude(group = "org.springframework.boot", module = "spring-boot-test-autoconfigure")
    exclude(group = "org.springframework", module = "spring-test")
}

dependencies {
    compileOnly("com.github.spotbugs:spotbugs-annotations")

    implementation(project(":cli:cli-core"))
    implementation(project(":cli:clients:platform-custom-component"))
    implementation(project(":cli:commands:component:init:openapi"))
    implementation("org.springframework.shell:spring-shell-core:${rootProject.libs.versions.spring.shell.get()}")

    testImplementation(project(":cli:cli-app"))
    testImplementation(project(":sdks:backend:java:component-api"))
    testImplementation(rootProject.libs.com.google.auto.service.auto.service)
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
}
