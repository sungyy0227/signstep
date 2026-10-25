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
        unitTests.all {
            it.systemProperty("androidProjectRoot", rootProject.projectDir.absolutePath)
            // Content and golden checks read files outside this module; re-run when they change.
            it.inputs.files(rootProject.file("test-fixtures/learning-golden.json"),
                rootProject.file("../src/content.js"), rootProject.file("../index.html"))
                .withPropertyName("prototypeSources").withPathSensitivity(PathSensitivity.RELATIVE)
            it.inputs.dir(rootProject.file("../assets/scenes"))
                .withPropertyName("prototypeScenes").withPathSensitivity(PathSensitivity.RELATIVE)
            it.inputs.dir("schemas").withPropertyName("roomSchemas").withPathSensitivity(PathSensitivity.RELATIVE)
        }
    }
}
// Every schema version is kept in git; migrations are tested against these files, never destructive.
room { schemaDirectory("$projectDir/schemas") }
dependencies {
    implementation(project(":domain"))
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
