version="1.0"

dependencies {
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-sensitive-data"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-worker:platform-workflow-worker-api"))

    implementation(project(":server:libs:modules:components:ai:llm"))
    //implementation(project(":server:libs:modules:components:ai:llm:amazon-bedrock"))
    implementation(project(":server:libs:modules:components:ai:llm:anthropic"))
    implementation(project(":server:libs:modules:components:ai:llm:azure-open-ai"))
    implementation(project(":server:libs:modules:components:ai:llm:deepseek"))
    implementation(project(":server:libs:modules:components:ai:llm:grok"))
    implementation(project(":server:libs:modules:components:ai:llm:groq"))
    implementation(project(":server:libs:modules:components:ai:llm:mistral"))
    implementation(project(":server:libs:modules:components:ai:llm:nvidia"))
    implementation(project(":server:libs:modules:components:ai:llm:ollama"))
    implementation(project(":server:libs:modules:components:ai:llm:open-ai"))
    implementation(project(":server:libs:modules:components:ai:llm:perplexity"))
    implementation(project(":server:libs:modules:components:ai:llm:router:nano-gpt"))
    implementation(project(":server:libs:modules:components:ai:llm:router:open-router"))
    implementation(project(":server:libs:modules:components:ai:llm:router:requesty"))
    implementation(project(":server:libs:modules:components:ai:llm:gemini"))

    testImplementation("com.openai:openai-java-client-okhttp")
}
