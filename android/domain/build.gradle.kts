plugins {
    alias(libs.plugins.kotlin.jvm)
    // Shared fakes/fixtures for other modules' tests; never part of production.
    `java-test-fixtures`
}
kotlin { jvmToolchain(17) }
dependencies {
    // Ports expose Flow/StateFlow; coroutines are the only non-stdlib core dependency.
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    // The shared LearningStore contract suite runs against the fake (JVM) and Room (device).
    testFixturesImplementation(libs.junit)
}

val reportRuntimeDependencies by tasks.registering {
    val runtime = configurations.named("runtimeClasspath")
    val destination = layout.buildDirectory.file("reports/architecture/runtime-dependencies.txt")
    inputs.files(runtime)
    outputs.file(destination)
    doLast {
        val coordinates = runtime.get().resolvedConfiguration.resolvedArtifacts.map {
            "${it.moduleVersion.id.group}:${it.name}:${it.moduleVersion.id.version}"
        }.sorted()
        destination.get().asFile.apply {
            parentFile.mkdirs()
            writeText(coordinates.joinToString("\n"))
        }
    }
}
