plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
}

loom {
    serverOnlyMinecraftJar()
}

dependencies {
    minecraft("com.mojang:minecraft:26.4.1")
    implementation("net.fabricmc:fabric-loader:0.20.1")
    implementation("net.fabricmc.fabric-api:fabric-api:0.170.1+26.4.1")
    implementation(project(":dust-monitor"))
    implementation(project(":dust-optimization"))
}

fabricApi {
    configureTests {
        createSourceSet.set(true)
        modId.set("ozcoden_dust_test")
        enableClientGameTests.set(false)
    }
}

tasks.jar {
    archiveBaseName.set("dust")
    from(project(":dust-optimization").extensions.getByType<SourceSetContainer>()["main"].output) {
        include("com/ozcoden/dust/optimization/CandidateFilter.class")
        include("com/ozcoden/dust/optimization/EmptyChunkDispatch.class")
        include("com/ozcoden/dust/optimization/BiomeCell.class")
    }
    for (module in listOf(":dust-core", ":dust-monitor")) {
        from(project(module).extensions.getByType<SourceSetContainer>()["main"].output)
    }
}

loom.runs.named("gameTest") {
    systemProperties.put("fabric-api.gametest.report-file", "reports/dust-tests.xml")
}

val selectionCheck = tasks.register<JavaExec>("checkSelection") {
    classpath = sourceSets["gametest"].runtimeClasspath
    mainClass.set("com.ozcoden.dust.fabric.SelectionChecks")
    maxHeapSize = "384m"
}

tasks.named("check") { dependsOn(selectionCheck) }
