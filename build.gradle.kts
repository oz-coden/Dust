plugins { base }

val compilerVersion = if (providers.gradleProperty("fabric").isPresent) 25 else 21

subprojects {
    apply(plugin = "java-library")
    group = "com.oz_coden.dust"
    version = "0.1.0-alpha.17"
    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(compilerVersion))
    }
    tasks.withType<JavaCompile>().configureEach {
        options.release.set(if (project.name == "dust-fabric") 25 else 21)
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    }
}

project(":dust-monitor") {
    dependencies { add("implementation", project(":dust-core")) }
}

project(":dust-optimization") {
    dependencies { add("api", project(":dust-core")) }
}

project(":dust-benchmark") {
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
