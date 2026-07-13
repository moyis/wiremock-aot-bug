package dev.moyis.wiremock_aot_bug

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class WiremockAotBugApplication

fun main(args: Array<String>) {
	runApplication<WiremockAotBugApplication>(*args)
}
