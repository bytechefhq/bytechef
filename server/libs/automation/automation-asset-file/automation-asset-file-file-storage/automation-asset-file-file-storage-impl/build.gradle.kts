dependencies {
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation(project(":server:libs:automation:automation-asset-file:automation-asset-file-file-storage:automation-asset-file-file-storage-api"))
    implementation(project(":server:libs:config:app-config"))

    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation(project(":server:libs:core:file-storage:file-storage-filesystem-impl"))
}
