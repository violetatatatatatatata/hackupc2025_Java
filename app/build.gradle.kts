plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.mirda2"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.mirda2"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

val generatedLauncherResources = layout.buildDirectory.dir("generated/res/launcherIcon")
val copyLauncherIcon by tasks.registering {
    val sourceIcon = layout.projectDirectory.file("src/main/res/logo.png")
    val outputIcon = generatedLauncherResources.map { it.file("drawable-nodpi/logo.png") }

    inputs.file(sourceIcon)
    outputs.file(outputIcon)

    doLast {
        val outputFile = outputIcon.get().asFile
        outputFile.parentFile.mkdirs()
        sourceIcon.asFile.copyTo(outputFile, overwrite = true)
    }
}

android.sourceSets.getByName("main").res.srcDir(generatedLauncherResources.get().asFile)
tasks.named("preBuild").configure {
    dependsOn(copyLauncherIcon)
}

dependencies {

    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}