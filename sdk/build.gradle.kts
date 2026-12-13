plugins {
    id("com.android.library")
    id("maven-publish")
}

android {
    namespace = "io.github.dappermint.reveal.sdk"
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }
    buildFeatures { aidl = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    publishing { singleVariant("release") { withSourcesJar() } }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

afterEvaluate {
    publishing.publications.create<MavenPublication>("release") {
        from(components["release"])
        groupId = "io.github.dappermint"
        artifactId = "reveal-sdk"
        version = "0.1.0"
    }
}

// Ship the original protocol sources. Generated Binder proxies embed absolute build paths.
tasks.withType<Jar>().configureEach {
    if (name == "sourceReleaseJar") {
        exclude("**/IReveal*.java")
        from("src/main/aidl")
    }
}
