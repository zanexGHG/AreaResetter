import groovy.json.JsonSlurper
import xyz.jpenilla.runpaper.task.RunServer
import xyz.jpenilla.runtask.task.AbstractRun

plugins {
    java
    `maven-publish`

    id("xyz.jpenilla.run-paper") version "3.0.2"
    id("io.freefair.lombok") version "9.2.0"

    // Staying on the Shadow 8.x line avoids requiring Gradle 9.
    id("com.gradleup.shadow") version "8.3.10"
}

group = "dev.zanex"

// CI stamps the commit onto the release with -Pversion=.
version = providers.gradleProperty("version").getOrElse("1.0.0")
description = "Thread-safe and incredibly fast area resetter for Paper/Folia servers."

val authors = "zanexGHG, Fynn"
val githubRepo = "zanexGHG/AreaResetter"

// Compiled against the oldest API we support, so newer-only methods cannot slip in.
val bukkitApiVersion = "1.13-R0.1-SNAPSHOT"

val fallbackMinecraftVersion = "26.2"
val fallbackRunJavaVersion = 25

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }

    withSourcesJar()
    withJavadocJar()
}

repositories {
    mavenCentral()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:$bukkitApiVersion")
    compileOnly("org.jetbrains:annotations:24.1.0")

    // Adventure 4.x and HikariCP 4.x are the last Java 8 compatible lines.
    implementation("net.kyori:adventure-platform-bukkit:4.4.1")
    implementation("net.kyori:adventure-text-minimessage:4.21.0")
    implementation("com.zaxxer:HikariCP:4.0.3")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("org.spigotmc:spigot-api:$bukkitApiVersion")
    testImplementation("com.zaxxer:HikariCP:4.0.3")
    testImplementation("com.mysql:mysql-connector-j:8.3.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"

    // Must stay at 8 so the plugin loads on 1.13-1.16 servers.
    options.release = 8
}

tasks.withType<Javadoc>().configureEach {
    options.encoding = "UTF-8"
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version,
        "description" to project.description,
        "authors" to authors,
        "githubRepo" to githubRepo,
    )

    inputs.properties(props)
    filteringCharset = "UTF-8"

    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.jar {
    archiveBaseName = rootProject.name
    archiveClassifier = "plain"
}

tasks.shadowJar {
    archiveBaseName = rootProject.name
    archiveClassifier = ""

    // Relocated so the bundled copies never clash with the server's own or another plugin's.
    relocate("com.zaxxer.hikari", "dev.zanex.arearesetter.libs.hikari")
    relocate("net.kyori", "dev.zanex.arearesetter.libs.kyori")
    relocate("org.slf4j", "dev.zanex.arearesetter.libs.slf4j")

    mergeServiceFiles()
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

class PaperVersion(val id: String, val supported: Boolean, val javaVersion: Int)

/** Paper's Fill API knows both the newest release and the JVM each version needs. */
@Suppress("UNCHECKED_CAST")
val paperVersions: List<PaperVersion> by lazy {
    try {
        val root = JsonSlurper()
            .parse(uri("https://fill.papermc.io/v3/projects/paper/versions").toURL(), "UTF-8") as Map<String, Any>

        (root["versions"] as List<Map<String, Any>>).map { entry ->
            val version = entry["version"] as Map<String, Any>
            val java = (version["java"] as Map<String, Any>)["version"] as Map<String, Any>

            PaperVersion(
                id = version["id"] as String,
                supported = (version["support"] as Map<*, *>)["status"] == "SUPPORTED",
                javaVersion = java["minimum"] as Int,
            )
        }
    } catch (e: Exception) {
        logger.info("Paper Fill API unreachable (${e.message}); using the pinned dev server version.")
        emptyList()
    }
}

// Override per run with: ./gradlew runServer -PmcVersion=1.13
val devServerVersion = findProperty("mcVersion")?.toString()
    ?: paperVersions.firstOrNull { it.supported }?.id
    ?: fallbackMinecraftVersion

val devServerJavaVersion = findProperty("runJavaVersion")?.toString()?.toInt()
    ?: paperVersions.firstOrNull { it.id == devServerVersion }?.javaVersion
    ?: fallbackRunJavaVersion

tasks.withType<AbstractRun>().configureEach {
    javaLauncher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(devServerJavaVersion)
    }
}

tasks.named<RunServer>("runServer") {
    minecraftVersion(devServerVersion)

    // Accepts the EULA for throwaway dev servers so eula.txt never needs editing.
    jvmArgs("-Dcom.mojang.eula.agree=true")
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            groupId = project.group.toString()
            artifactId = "arearesetter"
            version = project.version.toString()

            artifact(tasks.shadowJar)
            artifact(tasks.named("sourcesJar"))
            artifact(tasks.named("javadocJar"))

            pom {
                name = rootProject.name
                description = project.description
                url = "https://github.com/$githubRepo"

                licenses {
                    license {
                        name = "AreaResetter Public License v1.0"
                        url = "https://github.com/$githubRepo/blob/main/LICENSE"
                    }
                }

                developers {
                    authors.split(Regex(",\\s*")).forEach { author ->
                        developer {
                            id = author
                            name = author
                        }
                    }
                }

                scm {
                    connection = "scm:git:git://github.com/$githubRepo.git"
                    developerConnection = "scm:git:ssh://github.com/$githubRepo.git"
                    url = "https://github.com/$githubRepo"
                }
            }
        }
    }

    repositories {
        maven {
            name = "GitHubPackages"

            val repo = System.getenv("GITHUB_REPOSITORY")
                ?: providers.gradleProperty("gpr.repo").orNull
                ?: githubRepo

            url = uri("https://maven.pkg.github.com/$repo")

            credentials {
                username = System.getenv("GITHUB_ACTOR") ?: providers.gradleProperty("gpr.user").orNull ?: ""
                password = System.getenv("GITHUB_TOKEN") ?: providers.gradleProperty("gpr.key").orNull ?: ""
            }
        }
    }
}
