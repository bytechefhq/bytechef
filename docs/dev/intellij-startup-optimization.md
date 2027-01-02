# Faster server start for local development

## Recommended: start through Gradle in fast mode

```bash
./gradlew -p server/apps/server-app bootRun -Pfast
```

In IntelliJ, run or debug the `ServerApplication (Gradle Fast)` configuration. It starts the same task, so breakpoints
work as usual. To attach a debugger from elsewhere, add `--debug-jvm` and connect to port 5005.

`-Pfast` sets two things for `bootRun`:

- `spring.main.lazy-initialization=true`: a bean is created when it is first used
- `-Xmx1g`: a smaller heap

Beans that do work at start-up must not wait for their first use:

- `LazyInitializationConfiguration` keeps every `com.bytechef` bean that implements `InitializingBean` or has a
  `@PostConstruct` method. A `@Bean` method has to declare the concrete type for this to work.
- A bean that does such work in its constructor or in its `@Bean` method, or that listens to a queue, needs
  `@Lazy(false)`. `ReactorContextPropagationConfiguration` is an example.

Limits of fast mode:

- The first request to each page is slower.
- A broken bean definition shows up when the bean is first used, not at start. Start without `-Pfast` before you push
  a change to the Spring configuration.
- The heap is limited to 1 GB. Start without `-Pfast` for work that needs more.

## Measurements

Measured on 1 January 2027 on a Linux machine with 4 CPUs, with an already migrated database and the `dev,local`
profiles. Times are from the `Started ServerApplication` log line; Gradle adds about 30 seconds of its own.

| Start | Time | Memory |
|-------|------|--------|
| `bootRun` | 44-51 s | 1.2 GB |
| `bootRun -Pfast` | 33-39 s | 0.8 GB |
| `bootRun -Pfast` with five components | 26 s | 0.8 GB |
| IntelliJ classpath of class folders | not started after 250 s | |
| IntelliJ classpath with component jars, devtools restart off | 237 s | 1.1 GB |

## Why a plain IntelliJ run is slow

IntelliJ puts the class and resource folders of every module on the classpath, about 1,200 folders. Java searches
them one by one for each class and resource it looks up. In a profile of the start, 86% of the samples were in this search.
Gradle's `bootRun` uses the jar of each module, and Java reads the index of a jar only once.

The debugger itself adds only about 2 seconds.

The `ServerApplication (Fast Dev)` and `ServerApplication (Pre-built JARs)` configurations are plain IntelliJ runs, so
they are affected. The `intellij` profile they use reduces logging and turns Liquibase off. With that profile, new
database migrations do not run.

`useComponentJars=true` in `gradle.properties` puts the jars of the components on the IntelliJ classpath, after
`./gradlew buildComponentJars`. The other modules stay folders, so the start is still slow.

`ServerApplication (Gradle Delegated)` is the same as `bootRun` without `-Pfast`.

## Load fewer components

```bash
./gradlew -p server/apps/server-app bootRun -Pfast -PincludeComponents=http-client,script,var,data-mapper,logger
```

Use the name of the component's own directory, for example `amazon-bedrock` for `ai/llm/amazon-bedrock`. Unknown names
are ignored. `-PexcludeComponents=...` leaves out the listed components and has no effect together with
`includeComponents`. Both can also be set in `gradle.properties`.

## Find slow beans

```bash
SPRING_PROFILES_INCLUDE=startup-timing ./gradlew -p server/apps/server-app bootRun
```

This logs every bean whose initialization callbacks take more than 100 ms. Leave out `-Pfast`, otherwise most beans are
not created at start. Use `startup-analysis` instead for detailed auto-configuration logging.
