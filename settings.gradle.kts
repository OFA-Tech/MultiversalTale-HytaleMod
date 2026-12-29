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
// The -api copy holds ControlCore's next version while it is not released; -api-mt029 is this branch's fixed copy,
// at bb95ebff (0.29.0, not released), and exists only on the owner's PC, as does ScienceCore's -mt029.
val controlCore = listOf("../ControlCore-HytaleMod-api-mt029", "../ControlCore-HytaleMod").map(::file).firstOrNull { it.isDirectory }
if (controlCore != null) {
    includeBuild(controlCore) {
        dependencySubstitution {
            substitute(module("net.ofatech:controlcore")).using(project(":"))
        }
    }
}

// ScienceCore the same way. The -mt folder is this mod's fixed copy, at 0.4.0 (6ad0aa3, not tagged yet); it exists only on the owner's PC.
listOf("../ScienceCore-HytaleMod-mt029", "../ScienceCore-HytaleMod").map(::file).firstOrNull { it.isDirectory }?.let {
    includeBuild(it) {
        dependencySubstitution { substitute(module("net.ofatech:sciencecore")).using(project(":")) }
    }
}
