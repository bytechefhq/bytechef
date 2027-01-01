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

Beans that do work at start-up (`InitializingBean` or `@PostConstruct` classes in `com.bytechef`) are
still created at start. `LazyInitializationConfiguration` selects them. Scheduled triggers also keep working.

Limits of fast mode:

- The first request to each page is slower.
- A broken bean definition shows up when the bean is first used, not at start. Start without `-Pfast` before you push
  a change to the Spring configuration.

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

## Load fewer components

```bash
./gradlew -p server/apps/server-app bootRun -Pfast -PincludeComponents=http-client,script,var,data-mapper,logger
```

Names are directory names under `server/libs/modules/components/`. `-PexcludeComponents=...` loads all components
except the listed ones. Both can also be set in `gradle.properties`; refresh the Gradle project in IntelliJ after that.

## Find slow beans

Add the `startup-timing` profile to log every bean that takes more than 100 ms to initialize, or `startup-analysis` for
detailed auto-configuration logging.
