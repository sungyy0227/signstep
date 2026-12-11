import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}
// The presenter's demo build carries its own short-lived access token (server tools/issue-demo-token.ts).
// It lives only in git-ignored local.properties, never in source; debug and release builds stay without one.
val demoAccessToken: String =
    Properties()
        .apply { rootProject.file("local.properties").takeIf { it.isFile }?.reader()?.use { load(it) } }
        .getProperty("signstep.demoAccessToken", "")
        .trim()
android {
    namespace = "com.koreansignswipe"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.koreansignswipe"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "com.koreansignswipe.bootstrap.HiltTestRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        // QA only: en-XA (long accented text) and ar-XB (right to left) for the LOC-19 screen checks.
        debug { isPseudoLocalesEnabled = true }
        // Presentation APK: a debug build whose access token is built in, so no access setup is shown.
        create("demo") {
            initWith(getByName("debug"))
            isPseudoLocalesEnabled = false
            matchingFallbacks += "debug"
            buildConfigField("String", "DEMO_ACCESS_TOKEN", "\"$demoAccessToken\"")
        }
    }
    defaultConfig { buildConfigField("String", "DEMO_ACCESS_TOKEN", "\"\"") }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Switching to Japanese offline needs its resources already installed (Review Focus 5, LOC-17).
    bundle { language { enableSplit = false } }
    testOptions {
        managedDevices {
            // API 26 uses the AVD script: build-managed devices require API 27+.
            localDevices {
                listOf(32, 33, 37).forEach { api ->
                    create("pixelApi$api") {
                        device = "Pixel 2"
                        apiLevel = api
                        systemImageSource = "aosp"
                    }
                }
            }
        }
        unitTests.all {
            it.dependsOn(":domain:reportRuntimeDependencies")
            it.systemProperty("androidProjectRoot", rootProject.projectDir.absolutePath)
            // HtmlParityChecklistTest reads these, so a changed checklist, prototype or evidence reruns it.
            it.inputs.file(rootProject.file("docs/html-parity-checklist.md"))
            it.inputs.file(rootProject.file("../src/app.js"))
            it.inputs.dir(rootProject.file("app/src/androidTest"))
            it.inputs.dir(rootProject.file("data/src/androidTest"))
            it.inputs.dir(rootProject.file("app/src/main/res")) // JapaneseResourcesTest
        }
    }
}
// Lint indexes generated Hilt test sources too. Finish KSP before it reads those
// directories; otherwise a combined check + connected test can race regeneration.
tasks.matching { it.name.startsWith("lintAnalyzeDebug") }.configureEach {
    dependsOn("kspDebugKotlin", "kspDebugUnitTestKotlin", "kspDebugAndroidTestKotlin")
}
dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(libs.appcompat)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(testFixtures(project(":domain")))
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(testFixtures(project(":domain")))
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test.junit4)
    androidTestImplementation(libs.android.test.runner)
    androidTestImplementation(libs.android.test.rules)
    androidTestImplementation(libs.android.test.junit)
    // Compose's transitive 3.5.0 reflects an InputManager API removed in API 37.
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.hilt.testing)
    kspAndroidTest(libs.hilt.compiler)
    debugImplementation(libs.compose.test.manifest)
}

// Unreviewed language drafts are available for debug QA, never a release artifact.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(":data:verifyEditorialRelease")
}
// A demo APK without a valid token would show the setup step on stage; stop the build instead.
tasks.matching { it.name == "preDemoBuild" }.configureEach {
    doFirst {
        require(Regex("""[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""").matches(demoAccessToken)) {
            "local.properties에 signstep.demoAccessToken(server/tools/issue-demo-token.ts로 발급)이 필요합니다."
        }
    }
}
