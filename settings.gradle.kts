import java.util.Properties

pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") {
            content { includeGroupByRegex("net[.]fabricmc([.].*)?") }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "dust"
include("dust-core", "dust-server", "dust-network", "dust-client", "dust-monitor", "dust-optimization", "dust-benchmark")

// Resolve only requested targets. Old adapter flags continue to select the current generation.
val targets = Properties().apply {
    file("gradle/targets.properties").inputStream().use { load(it) }
}
val selected = providers.gradleProperty("dustTarget").orNull
val legacy = listOf("fabric", "paper", "forge").filter { providers.gradleProperty(it).isPresent }
require(selected == null || legacy.isEmpty()) { "Choose either -PdustTarget=<loader-version> or legacy adapter flags" }
val requested = if (selected == null) legacy.map { "$it-26.4.1" } else listOf(selected)
for (target in requested) {
    val adapter = requireNotNull(targets.getProperty(target)) {
        "Unknown Dust target $target. Available: ${targets.stringPropertyNames().sorted()}"
    }
    include(adapter)
}
