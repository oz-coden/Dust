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
include("dust-core", "dust-monitor", "dust-optimization", "dust-benchmark")
if (providers.gradleProperty("fabric").isPresent) include("dust-fabric")
