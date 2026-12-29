plugins {
    alias(libs.plugins.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

configurations.runtimeClasspath { resolutionStrategy.activateDependencyLocking() }

dependencies {
    api(libs.coroutines.core)
    testImplementation(libs.junit)
}
