plugins { alias(libs.plugins.kotlin.jvm) }
kotlin { jvmToolchain(17) }
dependencies { testImplementation(libs.junit) }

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
