import java.util.zip.ZipFile

plugins {
    java
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

group = "com.playcity"
version = "0.3.5"

// Override for forward-compatibility checks without raising the plugin's minimum API version.
val paperApiVersion = providers.gradleProperty("paperApiVersion")
    .orElse("26.2.build.112-stable")

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:${paperApiVersion.get()}")
    implementation("com.zaxxer:HikariCP:5.1.0")
    // Paper가 plugin.yml의 libraries 선언으로 런타임에 제공한다.
    compileOnly("org.mariadb.jdbc:mariadb-java-client:3.5.2")
    implementation("org.xerial:sqlite-jdbc:3.49.1.0")
    implementation("org.postgresql:postgresql:42.7.7")

    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("io.papermc.paper:paper-api:${paperApiVersion.get()}")
    testImplementation("org.mariadb.jdbc:mariadb-java-client:3.5.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.12.2")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
    from("LICENSE") {
        into("META-INF")
        rename { "LICENSE-Library.txt" }
    }
    from("NOTICE") {
        into("META-INF")
        rename { "NOTICE-Library.txt" }
    }
    from("THIRD_PARTY_NOTICES.md") {
        into("META-INF")
    }
    from("licenses") {
        into("META-INF/licenses/Library")
    }
}

tasks.jar {
    enabled = false
}

tasks.shadowJar {
    archiveClassifier.set(if (paperApiVersion.get() == "26.2.build.112-stable") "" else "api-check")
    mergeServiceFiles()
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.test {
    useJUnitPlatform()
}

val verifyDistribution by tasks.registering {
    dependsOn(tasks.shadowJar)
    doLast {
        val archive = tasks.shadowJar.get().archiveFile.get().asFile
        ZipFile(archive).use { zip ->
            check(zip.getEntry("com/playcity/library/LibraryPlugin.class") != null)
            check(zip.getEntry("org/mariadb/jdbc/Driver.class") == null) {
                "MariaDB Connector/J must remain an external Paper library"
            }
            check(zip.entries().asSequence().none { entry ->
                entry.name.startsWith("org/bukkit/") || entry.name.startsWith("io/papermc/")
            }) { "Paper/Bukkit API must not be bundled" }
            listOf(
                "META-INF/LICENSE-Library.txt",
                "META-INF/NOTICE-Library.txt",
                "META-INF/THIRD_PARTY_NOTICES.md",
                "META-INF/licenses/Library/Apache-2.0.txt",
                "META-INF/licenses/Library/BSD-2-Clause-pgJDBC.txt",
                "META-INF/licenses/Library/BSD-3-Clause-Zentus.txt",
                "META-INF/licenses/Library/MIT-SLF4J.txt",
                "META-INF/licenses/Library/MIT-Checker-Qual.txt",
                "META-INF/licenses/Library/NOTICE-sqlite-jdbc.txt"
            ).forEach { entry ->
                check(zip.getEntry(entry) != null) { "Missing distribution notice: $entry" }
            }
        }
    }
}

tasks.check {
    dependsOn(verifyDistribution)
}
