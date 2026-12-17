// Shared logic for all RobSoft order plugins (SupplyBoard free and, later, Pro).

dependencies {
    // The same server API at test time (only enums/types are used; no server is started).
    "testImplementation"("io.papermc.paper:paper-api:26.2.build.+")
    "testImplementation"(platform("org.junit:junit-bom:5.11.4"))
    "testImplementation"("org.junit.jupiter:junit-jupiter")
    "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    // Real SQLite for the storage tests (on a server, Paper provides the driver).
    "testRuntimeOnly"("org.xerial:sqlite-jdbc:3.47.1.0")
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
