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
if (providers.gradleProperty("fabric").isPresent) include("dust-fabric")
if (providers.gradleProperty("paper").isPresent) include("dust-paper")
if (providers.gradleProperty("forge").isPresent) include("dust-forge")
