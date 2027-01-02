version="1.0"

dependencies {
    testImplementation(project(":server:libs:modules:task-dispatchers:condition"))
    testImplementation(project(":server:libs:modules:task-dispatchers:fork-join"))
    testImplementation(project(":server:libs:modules:task-dispatchers:loop"))
}
