import java.time.Duration

plugins {
    java
    `maven-publish`
    id("com.azuredoom.hytale-tools") version "1.0.51"
    id("com.diffplug.spotless") version "8.10.4"
}

fun prop(name: String): String = project.property(name).toString()

group = prop("group")
version = prop("version")

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(prop("java_version").toInt()))
    withSourcesJar()
    withJavadocJar()
}

hytaleTools {
    javaVersion = prop("java_version").toInt()
    hytaleVersion = prop("hytale_version")
    manifestServerVersion = prop("manifestServerVersion")
    manifestGroup = prop("manifest_group")
    modId = prop("mod_id")
    modDescription = prop("mod_description")
    modUrl = prop("mod_url")
    mainClass = prop("main_class")
    modCredits = prop("mod_author")
    manifestDependencies = prop("manifest_dependencies")
    manifestOptionalDependencies = prop("manifest_opt_dependencies")
    curseforgeId = prop("curseforgeID")
    disabledByDefault = prop("disabled_by_default").toBoolean()
    includesPack = prop("includes_pack").toBoolean()
    patchline = prop("patchline")
    injectServerJavadocsIntoSources = prop("injectServerJavadocsIntoSources").toBoolean()
    generateAssetsBinary = prop("generateAssetsBinary").toBoolean()
    // Code of another project that the plugin packs into the jar by default. We do not use it.
    bundleAssetEditorRuntime = false
    findProperty("hytaleHomeOverride")?.let { hytaleHomeOverride = it.toString() }
}

repositories {
    mavenCentral()
}

spotless {
    java {
        target("src/*/java/**/*.java")
        palantirJavaFormat()
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// The few HelixCore and TechnicalCore types we call. Compile only, so they are never in the jar.
val stubs: SourceSet = sourceSets.create("stubs")

listOf("HelixCore", "TechnicalCore").forEach { mod ->
    val check = tasks.register<JavaExec>("check${mod}Stubs") {
        group = "verification"
        description = "Compares the $mod stubs with its jar or checkout, when there is one"
        classpath = sourceSets["test"].runtimeClasspath
        mainClass = "net.ofatech.multiversaltale.StubCheck"
        args(
            stubs.java.classesDirectory.get().asFile.path,
            file("../$mod-HytaleMod").path,
            layout.buildDirectory.dir("stub-check/$mod").get().asFile.path,
            mod,
        )
        dependsOn(stubs.classesTaskName)
    }
    tasks.named("check") { dependsOn(check) }
}
tasks.named("test") { dependsOn(stubs.classesTaskName) }

dependencies {
    compileOnly(stubs.output)
    // HelixCore's API hands out ControlCore's PlayerId.
    "stubsCompileOnly"("net.ofatech:controlcore:${prop("controlcore_version")}")

    compileOnly("com.google.auto.service:auto-service-annotations:1.1.1")
    annotationProcessor("com.google.auto.service:auto-service:1.1.1")

    // Shipped by the Hytale server, so it is not bundled.
    compileOnly("com.google.code.gson:gson:2.14.0")
    testImplementation("com.google.code.gson:gson:2.14.0")
    // Only for PageSelectorsTest: it has to intercept a final page.
    testImplementation("org.mockito:mockito-core:5.20.0")

    // ControlCore is its own mod on the server, so it is not bundled.
    compileOnly("net.ofatech:controlcore:${prop("controlcore_version")}")
    compileOnly("net.ofatech:sciencecore:${prop("sciencecore_version")}")
    testImplementation("net.ofatech:controlcore:${prop("controlcore_version")}")
    testImplementation("net.ofatech:sciencecore:${prop("sciencecore_version")}")
    // Loads ControlCore in the dev server (runServer) on the shared class path; vineMod would hide its classes.
    vineImplementation("net.ofatech:controlcore:${prop("controlcore_version")}")
    vineImplementation("net.ofatech:sciencecore:${prop("sciencecore_version")}")

    // Only for the codecs of what our blocks save; nothing else of the server runs in a test.
    testImplementation("com.hypixel.hytale:Server:${prop("hytale_version")}")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
    testCompileOnly("com.google.auto.service:auto-service-annotations:1.1.1")
    testAnnotationProcessor("com.google.auto.service:auto-service:1.1.1")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing"))
    // CI only: incremental builds re-read @AutoService classes from bytecode, where
    // @SuppressWarnings("rawtypes") is lost, so the processor warns again on local rebuilds.
    if (providers.gradleProperty("strict").isPresent) {
        options.compilerArgs.add("-Werror")
    }
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:-missing", "-quiet")
}

// runServer links run/mods/<Group>_<Name> (the plugin's data folder) to src/main/resources,
// so runtime files written there must never be packaged.
val runtimeDataFiles = listOf("players.json", "players.json.tmp", "*.broken-*", "places/**")

tasks.processResources {
    exclude(runtimeDataFiles)
}

tasks.named<Jar>("sourcesJar") {
    exclude(runtimeDataFiles)
}

// Not part of the build: what rooms cost per tick.
tasks.register<JavaExec>("measureRooms") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "net.ofatech.multiversaltale.application.room.RoomCostMeasurement"
}

tasks.test {
    useJUnitPlatform()
    // A skipped test is silent in Gradle's output.
    val assets = File(System.getenv("APPDATA") ?: "", "Hytale/install/release/package/game/latest/Assets.zip")
    doFirst {
        if (!assets.isFile) {
            logger.warn("Hytale's block, environment, texture and weather ids are NOT checked: no $assets")
        }
    }
    // Hytale classes that log (VoidWorldGenProvider and its like) load only with its own log manager.
    systemProperty("java.util.logging.manager", "com.hypixel.hytale.logger.backend.HytaleLogManager")
    // A test that never ends fails. Its own thread is needed to stop waiting for an endless loop.
    systemProperty("junit.jupiter.execution.timeout.default", "30s")
    systemProperty("junit.jupiter.execution.timeout.thread.mode.default", "SEPARATE_THREAD")
    timeout.set(Duration.ofMinutes(5))
}

// The run directory holds the server's log lock files (run/logs/*.lck), which Windows will not let Gradle
// hash while a server runs or after one crashed.
tasks.matching { it.name == "prepareRunServer" }.configureEach {
    doNotTrackState("The run directory contains locked server log files")
}

tasks.named<Jar>("jar") {
    archiveBaseName.set(prop("mod_name"))
    archiveVersion.set(prop("version"))
}

tasks.withType<Jar>().configureEach {
    from("LICENSE") { into("META-INF") }
}

// We ship no library, so every class is ours: not a stub of another mod's, nor what a build plugin adds.
val checkJar by tasks.registering {
    group = "verification"
    description = "Fails if the jar holds a class that is not ours, or no license"
    val jar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    inputs.file(jar)
    doLast {
        val tree = zipTree(jar.get())
        val foreign = tree.matching {
            include("**/*.class")
            exclude("net/ofatech/multiversaltale/**")
        }.files
        check(foreign.isEmpty()) { "The jar holds classes that are not ours: ${foreign.map { it.name }}" }
        check(!tree.matching { include("META-INF/LICENSE") }.isEmpty) { "The jar must hold LICENSE" }
    }
}
tasks.named("check") { dependsOn(checkJar) }

publishing {
    publications {
        create<MavenPublication>("mod") {
            artifactId = prop("mod_id").lowercase()
            // Only the jars: the Hytale tooling adds a dev-only runtime dependency that mods must not inherit.
            artifact(tasks.named("jar"))
            artifact(tasks.named("sourcesJar"))
            artifact(tasks.named("javadocJar"))
            pom {
                name.set(prop("mod_name"))
                description.set(prop("mod_description"))
                url.set(prop("mod_url"))
                licenses {
                    license { name.set(prop("mod_license")) }
                }
            }
        }
    }
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/${prop("github_repository")}")
            credentials {
                username = System.getenv("GITHUB_ACTOR")
                password = System.getenv("GITHUB_TOKEN")
            }
        }
    }
}
