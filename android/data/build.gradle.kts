plugins { alias(libs.plugins.android.library) }
android {
    namespace = "com.koreansignswipe.data"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(project(":domain"))
    testImplementation(libs.junit)
}
