# wiremock-spring-boot: `processTestAot` never exits

Minimal reproduction: Spring's test AOT processing (`processTestAot`) hangs forever
when any `@SpringBootTest` class is annotated with `@EnableWireMock`.

## Versions

- Spring Boot 4.1.0 (`org.springframework.boot.aot` Gradle plugin)
- wiremock-spring-boot 4.2.1
- JDK 25, Kotlin 2.3.21

## Reproduce

```bash
./gradlew processTestAot
```

The task processes the single test context, writes all AOT sources, then hangs
forever (Gradle stays at `EXECUTING`). `./gradlew test` hangs the same way, since
the AOT plugin wires `test` → `aotTestClasses` → `processTestAot`.

Remove `@EnableWireMock` from `WiremockAotBugApplicationTests` and the task
completes in seconds.

## Root cause

`WireMockContextCustomizer` starts a WireMock (Jetty) server while the test context
is loaded for AOT processing, but nothing stops it in that mode — server shutdown is
tied to the JUnit/test-context lifecycle, which never runs during AOT processing.

Jetty's `qtp*` threads are non-daemon, so after `SpringBootTestAotProcessor.main()`
returns the JVM cannot exit, and Gradle waits on the forked process forever.

Thread dump of the hung JVM shows processing already finished — no main thread, only
`DestroyJavaVM` plus the leaked WireMock server threads:

```
"DestroyJavaVM" #115 prio=5 ... waiting on condition
"qtp1733354369-42-acceptor-1@...-oejs.NetworkTrafficServerConnector@...{HTTP/1.1, (http/1.1, h2c)}{0.0.0.0:61172}" ... WAITING (parking)
"qtp1733354369-45" ... TIMED_WAITING (parking)
...
```

## Workaround

Wrap the processor main class and force-exit once processing completes:

```kotlin
object TestAotLauncher {
    @JvmStatic
    fun main(args: Array<String>) {
        org.springframework.boot.test.context.SpringBootTestAotProcessor.main(args)
        kotlin.system.exitProcess(0)
    }
}
```

```kotlin
tasks.named<org.springframework.boot.gradle.tasks.aot.ProcessTestAot>("processTestAot") {
    mainClass.set("com.example.TestAotLauncher")
}
```

## Suggested fix

Stop the servers created by `WireMockContextCustomizer` when the context is closed
(e.g. register them as `DisposableBean`s / context close listeners), or start Jetty
with daemon threads.
