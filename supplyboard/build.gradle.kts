dependencies {
    "implementation"(project(":core"))
}

tasks.named<ProcessResources>("processResources") {
    // Rebuild plugin.yml whenever the version changes (otherwise Gradle reuses the old one).
    inputs.property("version", project.version)
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

// Bundle the core classes into the Lite plugin jar (no extra libraries needed).
tasks.named<Jar>("jar") {
    archiveBaseName.set("SupplyBoard")
    dependsOn(":core:classes")
    from(project(":core").the<SourceSetContainer>()["main"].output)
    // Remove jars from older versions/names so only one plugin jar is ever in build/libs.
    doFirst { delete(fileTree(destinationDirectory) { include("*.jar") }) }
}
