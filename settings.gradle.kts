pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven {
            name = "AzureDoom Maven"
            url = uri("https://maven.azuredoom.com/mods")
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = providers.gradleProperty("mod_name").get()

// Builds ControlCore from the sibling checkout: GitHub Packages asks for a login even to read a public package.
// The -api copy holds ControlCore's next version while it is not released.
val controlCore = listOf("../ControlCore-HytaleMod-api-0.27", "../ControlCore-HytaleMod").map(::file).firstOrNull { it.isDirectory }
if (controlCore != null) {
    includeBuild(controlCore) {
        dependencySubstitution {
            substitute(module("net.ofatech:controlcore")).using(project(":"))
        }
    }
}

// ScienceCore the same way. The -api folder is a fixed copy that exists only on the owner's PC.
listOf("../ScienceCore-HytaleMod-api", "../ScienceCore-HytaleMod").map(::file).firstOrNull { it.isDirectory }?.let {
    includeBuild(it) {
        dependencySubstitution { substitute(module("net.ofatech:sciencecore")).using(project(":")) }
    }
}
