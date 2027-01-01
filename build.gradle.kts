plugins { base }

val adapters = setOf("dust-fabric", "dust-paper", "dust-forge")
val portable = setOf("dust-core", "dust-monitor", "dust-server", "dust-network", "dust-client", "dust-optimization")
val compilerVersion = if (subprojects.any { it.name in adapters }) 25 else 21

subprojects {
    apply(plugin = "java-library")
    group = "com.oz_coden.dust"
    version = "0.1.0-alpha.52"
    val bytecodeVersion = when (name) {
        in portable -> 17
        in adapters -> 25
        else -> 21
    }
    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(compilerVersion))
        sourceCompatibility = JavaVersion.toVersion(bytecodeVersion)
        targetCompatibility = JavaVersion.toVersion(bytecodeVersion)
    }
    tasks.withType<JavaCompile>().configureEach {
        options.release.set(bytecodeVersion)
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    }
}

project(":dust-client") {
    dependencies { add("implementation", project(":dust-core")) }
}

project(":dust-monitor") {
    dependencies { add("implementation", project(":dust-core")) }
}

project(":dust-optimization") {
    dependencies { add("api", project(":dust-core")) }
}

project(":dust-benchmark") {
    for (module in listOf(":dust-server", ":dust-client", ":dust-network")) {
        dependencies { add("implementation", project(module)) }
    }
    dependencies { add("implementation", project(":dust-optimization")) }
    dependencies { add("implementation", project(":dust-monitor")) }
    val sources = extensions.getByType<SourceSetContainer>()
    val checks = sources.create("checks") {
        compileClasspath += sources["main"].runtimeClasspath
        runtimeClasspath += sources["main"].runtimeClasspath
    }
    val verify = tasks.register<JavaExec>("verifyScheduler") {
        classpath = checks.runtimeClasspath
        mainClass.set("com.oz_coden.dust.benchmark.Checks")
    }
    tasks.named("test") { dependsOn(verify) }
    tasks.register<JavaExec>("simulate") {
        classpath = sources["main"].runtimeClasspath
        mainClass.set("com.oz_coden.dust.benchmark.Replay")
    }
}

tasks.named("check") { dependsOn(":dust-benchmark:check") }

configure(subprojects.filter { it.name == "dust-paper" || it.name == "dust-forge" }) {
    dependencies { add("implementation", project(":dust-monitor")) }
    tasks.named<ProcessResources>("processResources") {
        val release = project.version.toString()
        inputs.property("version", release)
        filesMatching(listOf("plugin.yml", "META-INF/mods.toml")) {
            expand("version" to release)
        }
    }
    tasks.named<Jar>("jar") {
        from(project(":dust-monitor").extensions.getByType<SourceSetContainer>()["main"].output) {
            include("**/ServerMonitor.class", "**/TickWindow*.class", "**/ChunkActivity*.class")
        }
        from(project(":dust-core").extensions.getByType<SourceSetContainer>()["main"].output) {
            include("**/TickBudget.class", "**/Percentiles.class")
        }
    }
}
