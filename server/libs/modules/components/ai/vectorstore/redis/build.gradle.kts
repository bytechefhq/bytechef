version="1.0"

tasks.jar {
    archiveBaseName.set("component-vectorstore-redis")
}

dependencies {
    implementation("org.springframework.ai:spring-ai-redis-store")
}
