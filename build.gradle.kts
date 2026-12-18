// Lowest supported server API. Change here only (also used by the tests in core).
extra["paperApi"] = "io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT"

allprojects {
    group = "com.robsoft"
    version = "0.3.0"
}

subprojects {
    apply(plugin = "java-library")

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://jitpack.io")
    }

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    }

    dependencies {
        // Compiled against the OLDEST supported server (Paper 1.21.11), so one jar runs on 1.21.11 and all 26.x.
        // Using an API added after 1.21.11 is then a compile error instead of a crash on older servers.
        "compileOnly"(rootProject.extra["paperApi"] as String)
        // Classic Vault economy API. At runtime it is provided by Vault or VaultUnlocked (which is backward-compatible).
        "compileOnly"("com.github.MilkBowl:VaultAPI:1.7.1") { isTransitive = false }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        // Java 21 bytecode: Paper 1.21.11 servers run on Java 21; 26.x servers (Java 25) run it too.
        options.release.set(21)
    }
}
