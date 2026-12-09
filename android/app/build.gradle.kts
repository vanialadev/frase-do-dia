import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

// O arquivo google-services.json vem do Console do Firebase (veja o README). Sem ele o app compila,
// mas mostra um aviso na tela de entrada em vez de funcionar.
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

android {
    namespace = "app.phrases.daily"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.phrases.daily"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // IDs de TESTE do AdMob. Antes de publicar, troque os do release pelos seus.
        manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        resValue("string", "admob_banner_id", "ca-app-pub-3940256099942544/6300978111")
    }

    buildFeatures { compose = true; buildConfig = true }

    buildTypes {
        // Debug: back-end no computador, alcançado pelo cabo com `adb reverse tcp:3100 tcp:3100`.
        debug {
            val apiUrl = providers.gradleProperty("apiUrl").getOrElse("http://localhost:3100")
            buildConfigField("String", "API_URL", "\"$apiUrl\"")
        }
        release {
            // IDs reais do AdMob (app Frase do Dia). No debug ficam os IDs de teste do Google.
            manifestPlaceholders["admobAppId"] = "ca-app-pub-5596348008142385~4652487339"
            resValue("string", "admob_banner_id", "ca-app-pub-5596348008142385/5185297813")
            val apiUrl = providers.gradleProperty("apiUrl").getOrElse("https://frase-do-dia-api.onrender.com")
            buildConfigField("String", "API_URL", "\"$apiUrl\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":shared:feature-auth"))
    implementation(project(":shared:feature-quotes"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    implementation(libs.billing)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.messaging)
    implementation(libs.coroutines.play)
}
