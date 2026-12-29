import com.google.protobuf.gradle.id

plugins {
    id("com.bytechef.java-common-conventions")
    id("com.google.protobuf")
    `java-library`
    id("io.spring.dependency-management")
}

// The protobuf plugin resolves protoc and the gRPC generator outside the project classpaths, so neither gets its version
// from a BOM. The versions are read from the Spring Boot BOM to match the protobuf and gRPC libraries.
dependencyManagement {
    imports {
        mavenBom(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES)
    }
}

val bomProperties: Map<String, String> = dependencyManagement.importedProperties

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:${bomProperties.getValue("protobuf-java.version")}"
    }

    plugins {
        id("grpc") {
            artifact = "io.grpc:protoc-gen-grpc-java:${bomProperties.getValue("grpc-java.version")}"
        }
    }

    generateProtoTasks {
        all().forEach { task ->
            task.plugins {
                id("grpc")
            }
        }
    }
}

dependencies {
    api("com.google.protobuf:protobuf-java")
    api("io.grpc:grpc-protobuf")
    api("io.grpc:grpc-stub")

    compileOnly("org.apache.tomcat:annotations-api:6.0.53")
}

tasks.matching {
    it.name.startsWith("checkstyle") || it.name.startsWith("pmd") || it.name.startsWith("spotbugs")
}.configureEach {
    enabled = false
}
