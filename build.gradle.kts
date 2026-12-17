allprojects {
    group = "com.robsoft"
    version = "0.2.0"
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
        "compileOnly"("io.papermc.paper:paper-api:26.2.build.+")
        // Classic Vault economy API. At runtime it is provided by Vault or VaultUnlocked (which is backward-compatible).
        "compileOnly"("com.github.MilkBowl:VaultAPI:1.7.1") { isTransitive = false }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(25)
    }
}
