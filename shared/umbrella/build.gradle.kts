// Só iOS: junta todos os módulos num framework único ("Shared").
plugins { alias(libs.plugins.kotlin.multiplatform) }

val modules = listOf("core", "network", "feature-auth", "feature-quotes")

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
            modules.forEach { export(project(":shared:$it")) }
        }
    }
    sourceSets {
        commonMain.dependencies {
            modules.forEach { api(project(":shared:$it")) }
        }
    }
}
