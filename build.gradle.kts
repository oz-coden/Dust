plugins { base }

subprojects {
    apply(plugin = "java-library")
    group = "com.ozcoden.dust"
    version = "0.1.0-SNAPSHOT"
    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(21))
    }
    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    }
}

project(":dust-optimization") {
    dependencies.add("api", project(":dust-core"))
}

project(":dust-benchmark") {
    dependencies.add("implementation", project(":dust-optimization"))
    val sources = extensions.getByType<SourceSetContainer>()
    val checks = sources.create("checks") {
        compileClasspath += sources["main"].runtimeClasspath
        runtimeClasspath += sources["main"].runtimeClasspath
    }
    val verify = tasks.register<JavaExec>("verifyScheduler") {
        classpath = checks.runtimeClasspath
        mainClass.set("com.ozcoden.dust.benchmark.Checks")
    }
    tasks.named("test") { dependsOn(verify) }
    tasks.register<JavaExec>("simulate") {
        classpath = sources["main"].runtimeClasspath
        mainClass.set("com.ozcoden.dust.benchmark.Replay")
    }
}

tasks.named("check") { dependsOn(":dust-benchmark:check") }
