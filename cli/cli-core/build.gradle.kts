plugins {
    id("com.bytechef.java-library-conventions")
}

val skeletonLibraries by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false

    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
    }
}

dependencies {
    compileOnly("com.github.spotbugs:spotbugs-annotations")

    implementation("com.fasterxml.jackson.core:jackson-databind")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")

    skeletonLibraries(project(":sdks:backend:java:automation:project-api"))
    skeletonLibraries(project(":sdks:backend:java:component-api"))
    skeletonLibraries(project(":sdks:backend:java:definition-api"))
    skeletonLibraries(project(":sdks:backend:java:embedded:integration-api"))
    skeletonLibraries(project(":sdks:backend:java:workflow-api"))

    testImplementation(project(":sdks:backend:java:automation:project-api"))
    testImplementation(project(":sdks:backend:java:embedded:integration-api"))
    testImplementation(rootProject.libs.com.google.auto.service.auto.service)
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
}

tasks.processResources {
    from(skeletonLibraries) {
        into("skeleton/libs")
        rename { fileName -> fileName.replace(Regex("-[0-9.]+\\.jar$"), ".jar") }
    }

    from(rootProject.layout.projectDirectory) {
        include("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties")
        into("skeleton/gradle")
    }
}
