dependencies {
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:platform:platform-data-table:platform-data-table-file-storage:platform-data-table-file-storage-api"))

    testImplementation("io.awspring.cloud:spring-cloud-aws-starter-s3")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:localstack")
    testImplementation(project(":server:libs:config:jackson-config"))
    testImplementation(project(":server:libs:core:file-storage:file-storage-base64-impl"))
    testImplementation(project(":server:libs:core:file-storage:file-storage-filesystem-impl"))
    testImplementation(project(":server:libs:core:tenant:tenant-api"))
    testImplementation(project(":server:libs:test:test-support"))

    testImplementation(project(":server:ee:libs:core:file-storage:file-storage-aws:file-storage-aws-api"))
    testImplementation(project(":server:ee:libs:core:file-storage:file-storage-aws:file-storage-aws-impl"))
}
