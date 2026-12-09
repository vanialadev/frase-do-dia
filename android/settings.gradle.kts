rootProject.name = "phrases"

pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}

include(":app")

// O código compartilhado fica fora desta pasta, ao lado de android/, ios/ e backend/.
val sharedModules = listOf("core", "network", "feature-auth", "feature-quotes", "umbrella")
sharedModules.forEach { include(":shared:$it") }
project(":shared").projectDir = file("../shared")
sharedModules.forEach { project(":shared:$it").projectDir = file("../shared/$it") }
