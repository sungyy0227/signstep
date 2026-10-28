plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}
android {
    namespace = "com.koreansignswipe.data"
    compileSdk = 37
    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        managedDevices {
            localDevices { create("pixelApi33") { device = "Pixel 2"; apiLevel = 33; systemImageSource = "aosp" } }
        }
        unitTests.all {
            it.systemProperty("androidProjectRoot", rootProject.projectDir.absolutePath)
            // Content and golden checks read files outside this module; re-run when they change.
            it.inputs.files(rootProject.file("test-fixtures/learning-golden.json"),
                rootProject.file("../src/content.js"), rootProject.file("../index.html"))
                .withPropertyName("prototypeSources").withPathSensitivity(PathSensitivity.RELATIVE)
            it.inputs.dir(rootProject.file("../assets/scenes"))
                .withPropertyName("prototypeScenes").withPathSensitivity(PathSensitivity.RELATIVE)
            it.inputs.dir("src/main/assets").withPropertyName("languageAssets").withPathSensitivity(PathSensitivity.RELATIVE)
            it.inputs.file(rootProject.file("docs/localization-review.csv"))
            // ShopTaxonomyAdapterTest checks the bundled interpreter text against the server taxonomy.
            it.inputs.file(rootProject.file("../server/src/taxonomy.json")).withPropertyName("serverTaxonomy").withPathSensitivity(PathSensitivity.RELATIVE)
            it.inputs.dir(rootProject.file("app/src/main/res"))
            it.inputs.dir("schemas").withPropertyName("roomSchemas").withPathSensitivity(PathSensitivity.RELATIVE)
        }
    }
}
// Every schema version is kept in git; migrations are tested against these files, never destructive.
room { schemaDirectory("$projectDir/schemas") }
dependencies {
    implementation(project(":domain"))
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    androidTestImplementation(libs.room.testing)
    // api: app bootstrap assembles SignSwipeDatabase (a RoomDatabase); UI imports are still checked.
    api(libs.room.runtime)
    ksp(libs.room.compiler)
    // Local playback of the bundled Korean clips (no network, no TTS call).
    implementation(libs.media3.exoplayer)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(testFixtures(project(":domain")))
    androidTestImplementation(testFixtures(project(":domain")))
    androidTestImplementation(libs.android.test.runner)
    androidTestImplementation(libs.android.test.junit)
}

// Release uses the exact same tested validator, with real bundled content rather than approved fixtures.
val verifyEditorialRelease by tasks.registering(Test::class) {
    val debugTests = tasks.named<Test>("testDebugUnitTest")
    dependsOn(debugTests)
    testClassesDirs = debugTests.get().testClassesDirs
    classpath = debugTests.get().classpath
    systemProperty("androidProjectRoot", rootProject.projectDir.absolutePath)
    systemProperty("editorialRelease", "true")
    filter { includeTestsMatching("*EditorialReleaseTest") }
    inputs.dir("src/main/assets")
    inputs.file(rootProject.file("docs/localization-review.csv"))
    inputs.dir(rootProject.file("app/src/main/res"))
}

androidComponents {
    onVariants(selector().all()) { variant ->
        variant.androidTest?.sources?.assets?.addStaticSourceDirectory("$projectDir/schemas")
    }
}
