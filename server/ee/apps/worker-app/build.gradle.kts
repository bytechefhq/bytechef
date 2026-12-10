group = "com.bytechef.worker"
description = ""

springBoot {
    mainClass.set("com.bytechef.ee.worker.WorkerApplication")
}

dependencies {
    implementation("org.apache.commons:commons-lang3")
    implementation("org.springframework.ai:spring-ai-autoconfigure-model-tool")
    implementation("org.springframework.boot:spring-boot-starter-amqp")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-aspectj")
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-jms")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-opentelemetry")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.cloud:spring-cloud-starter-loadbalancer")
    implementation(project(":server:libs:platform:platform-ai:platform-ai-api"))
    implementation(project(":server:libs:atlas:atlas-execution:atlas-execution-service"))
    implementation(project(":server:libs:atlas:atlas-file-storage:atlas-file-storage-impl"))
    implementation(project(":server:libs:atlas:atlas-worker:atlas-worker-config"))
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:config:async-config"))
    implementation(project(":server:libs:config:cache-config"))
    implementation(project(":server:libs:config:environment-config"))
    implementation(project(":server:libs:config:eval-config"))
    implementation(project(":server:libs:config:jackson-config"))
    implementation(project(":server:libs:config:logback-config"))
    implementation(project(":server:libs:config:messages-config"))
    implementation(project(":server:libs:core:commons:commons-data"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:evaluator:evaluator-impl"))
    implementation(project(":server:libs:core:encryption:encryption-filesystem"))
    implementation(project(":server:libs:core:encryption:encryption-impl"))
    implementation(project(":server:libs:core:encryption:encryption-property"))
    implementation(project(":server:libs:core:message:message-broker:message-broker-amqp"))
    implementation(project(":server:libs:core:message:message-broker:message-broker-kafka"))
    implementation(project(":server:libs:core:message:message-broker:message-broker-redis"))
    implementation(project(":server:libs:core:message:message-event:message-event-impl"))
    implementation(project(":server:libs:platform:platform-data-storage:platform-data-storage-file-storage:platform-data-storage-file-storage-service"))
    implementation(project(":server:libs:core:file-storage:file-storage-base64-impl"))
    implementation(project(":server:libs:core:file-storage:file-storage-filesystem-impl"))
    implementation(project(":server:libs:platform:platform-file-storage:platform-file-storage-impl"))
    implementation(project(":server:libs:platform:platform-component:platform-component-api"))
    implementation(project(":server:libs:platform:platform-component:platform-component-context:platform-component-context-service"))
    implementation(project(":server:libs:platform:platform-component:platform-component-log:platform-component-log-service"))
    implementation(project(":server:libs:platform:platform-component:platform-component-runner:platform-component-runner-docker"))
    implementation(project(":server:libs:platform:platform-component:platform-component-service"))
    implementation(project(":server:libs:platform:platform-worker"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-execution:platform-workflow-execution-token-service"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-worker:platform-workflow-worker-api"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-worker:platform-workflow-worker-impl"))

    run {
        rootProject.subprojects
            .asSequence()
            .filter { it.path.startsWith(":server:libs:modules:components") }
            .filterNot { it.path in setOf(
                ":server:libs:modules:components:ai:agent:chat-memory:chat-memory-builtin",
                ":server:libs:modules:components:deepgram",
                ":server:libs:modules:components:example") }
            .sortedBy { it.path }
            .forEach { implementation(project(it.path)) }
    }

    implementation(project(":server:ee:libs:atlas:atlas-execution:atlas-execution-remote-client"))
    implementation(project(":server:ee:libs:config:microservice-config"))
    implementation(project(":server:ee:libs:core:remote:remote-grpc"))
    implementation(project(":server:ee:libs:embedded:embedded-connected-user:embedded-connected-user-remote-security"))
    implementation(project(":server:ee:libs:platform:platform-ai:platform-ai-auto-memory:platform-ai-auto-memory-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-ai:platform-ai-skill:platform-ai-skill-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-ai:platform-ai-usage:platform-ai-usage-recorder"))
    implementation(project(":server:ee:libs:platform:platform-ai:platform-ai-usage:platform-ai-usage-remote-client"))
    implementation(project(":server:ee:libs:config:observability-config"))
    implementation(project(":server:ee:libs:config:tenant-multi-data-config"))
    implementation(project(":server:ee:libs:core:discovery:discovery-metadata-api"))
    implementation(project(":server:ee:libs:core:discovery:discovery-redis"))
    implementation(project(":server:ee:libs:automation:automation-component-rule:automation-component-rule-workspace"))
    implementation(project(":server:ee:libs:automation:automation-configuration:automation-configuration-remote-client"))
    implementation(project(":server:ee:libs:embedded:embedded-configuration:embedded-configuration-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-component:platform-component-remote-grpc"))
    implementation(project(":server:ee:libs:platform:platform-component:platform-component-runner-aws-batch"))
    implementation(project(":server:ee:libs:platform:platform-component:platform-component-runner-kubernetes"))
    implementation(project(":server:ee:libs:platform:platform-code-workflow:platform-code-workflow-configuration:platform-code-workflow-configuration-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-code-workflow:platform-code-workflow-file-storage:platform-code-workflow-file-storage-impl"))
    implementation(project(":server:ee:libs:platform:platform-component-rule:platform-component-rule-enforcer"))
    implementation(project(":server:ee:libs:platform:platform-component-rule:platform-component-rule-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-configuration:platform-configuration-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-connection:platform-connection-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-data-storage:platform-data-storage-jdbc:platform-data-storage-jdbc-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-data-table:platform-data-table-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-knowledge-base:platform-knowledge-base-remote-client"))
    implementation(project(":server:ee:libs:automation:automation-task:automation-task-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-scheduler:platform-scheduler-remote-client"))
    implementation(project(":server:ee:libs:platform:platform-workflow:platform-workflow-worker:platform-workflow-worker-remote-grpc"))

    implementation(project(":server:ee:libs:modules:components:api-platform"))
    implementation(project(":server:ee:libs:modules:components:app-event"))
    implementation(project(":server:ee:libs:modules:components:code-workflow"))
    implementation(project(":server:ee:libs:modules:components:connected-user-workflow"))
    implementation(project(":server:ee:libs:modules:components:field-mapping"))
    implementation(project(":server:ee:libs:modules:components:request"))

    runtimeOnly("org.postgresql:postgresql")

    testImplementation("io.grpc:grpc-api")
    testImplementation(project(":server:ee:libs:platform:platform-component-rule:platform-component-rule-api"))
    testImplementation(project(":server:libs:core:message:message-broker:message-broker-memory"))
    testImplementation(project(":server:libs:test:test-int-support"))
}
