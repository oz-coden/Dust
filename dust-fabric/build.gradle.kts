plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
}

loom {
    splitEnvironmentSourceSets()
    mods {
        create("oz_coden_dust") {
            sourceSet(sourceSets["main"])
            sourceSet(sourceSets["client"])
        }
    }
}

val gameVersion = "26.4.1"
sourceSets["main"].java.srcDir(rootProject.file("minecraft/$gameVersion/src/main/java"))

dependencies {
    minecraft("com.mojang:minecraft:$gameVersion")
    implementation("net.fabricmc:fabric-loader:0.20.1")
    implementation("net.fabricmc.fabric-api:fabric-api:0.170.1+26.4.1")
    implementation(project(":dust-monitor"))
    implementation(project(":dust-server"))
    implementation(project(":dust-network"))
    "clientImplementation"(project(":dust-client"))
    implementation(project(":dust-optimization"))
}

fabricApi {
    configureTests {
        createSourceSet.set(true)
        modId.set("oz_coden_dust_test")
        enableClientGameTests.set(false)
    }
}

tasks.jar {
    archiveBaseName.set("dust")
    from(project(":dust-optimization").extensions.getByType<SourceSetContainer>()["main"].output) {
        include("com/oz_coden/dust/optimization/CandidateFilter.class")
        include("com/oz_coden/dust/optimization/EmptyChunkDispatch.class")
        include("com/oz_coden/dust/optimization/BiomeCell.class")
        include("com/oz_coden/dust/optimization/RangeResults.class")
    }
    for (module in listOf(":dust-core", ":dust-monitor", ":dust-server", ":dust-network", ":dust-client")) {
        from(project(module).extensions.getByType<SourceSetContainer>()["main"].output)
    }
}

loom.runs.named("gameTest") {
    systemProperties.put("fabric-api.gametest.report-file", "reports/dust-tests.xml")
}

val selectionCheck = tasks.register<JavaExec>("checkSelection") {
    classpath = sourceSets["gametest"].runtimeClasspath
    mainClass.set("com.oz_coden.dust.fabric.SelectionChecks")
    maxHeapSize = "384m"
}

tasks.named("check") { dependsOn(selectionCheck) }

// Only the dimension fixture is shared. The comparison mod must run without Dust.
val comparison = sourceSets.create("comparison") {
    java.srcDir("src/gametest/java")
    java.include("com/oz_coden/dust/comparison/**", "com/oz_coden/dust/fabric/testmixin/TerrainMixin.java")
    compileClasspath = sourceSets["main"].compileClasspath
}

val comparisonJar = tasks.register<Jar>("comparisonJar") {
    from(comparison.output)
    destinationDirectory.set(layout.buildDirectory.dir("comparison/fixture"))
    archiveFileName.set("comparison.jar")
}

val runtimeArtifacts = configurations["runtimeClasspath"].incoming
val comparisonClasspath = runtimeArtifacts.artifactView {
    componentFilter { id ->
        id !is org.gradle.api.artifacts.component.ProjectComponentIdentifier &&
            !(id is org.gradle.api.artifacts.component.ModuleComponentIdentifier && id.group == "net.fabricmc.fabric-api")
    }
}.files
val comparisonMods = runtimeArtifacts.artifactView {
    componentFilter { id ->
        id is org.gradle.api.artifacts.component.ModuleComponentIdentifier &&
            id.group == "net.fabricmc.fabric-api" && id.module in setOf("fabric-api", "fabric-gametest-api-v1")
    }
}.files

tasks.register<Sync>("prepareComparison") {
    group = "verification"
    description = "Stage an isolated launcher, the workload fixture and the server mod for compare_fabric.py."
    into(layout.buildDirectory.dir("comparison/runtime"))
    from(comparisonJar)
    from(tasks.jar) { rename { "dust.jar" } }
    from(comparisonMods) { into("mods") }
    inputs.files(comparisonClasspath)
    doLast {
        check(comparisonMods.files.size == 2) { "Expected Fabric API and the GameTest API" }
        destinationDir.resolve("classpath.txt").writeText(comparisonClasspath.asPath)
    }
}
