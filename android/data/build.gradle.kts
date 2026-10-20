plugins { alias(libs.plugins.android.library) }
android {
    namespace = "com.koreansignswipe.data"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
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
        }
    }
}
dependencies {
    implementation(project(":domain"))
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(testFixtures(project(":domain")))
}
