plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.build.config)
    alias(libs.plugins.kotlin.binary.compatibility.validator)
    `maven-publish`
}

group = "com.maximums.logkcp"
version = "0.1.0"

repositories {
    mavenCentral()
    gradlePluginPortal()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}