plugins {
    kotlin("jvm") version "1.9.20"
    groovy
}

group = "com.tradebox"
version = "1.0-DEMO"

repositories {
    mavenCentral()
}

dependencies {
    // Kotlin
    implementation(kotlin("stdlib"))

    // Groovy (for dynamic script execution)
    implementation("org.codehaus.groovy:groovy-all:3.0.19")

    // TA4J for technical analysis indicators
    implementation("org.ta4j:ta4j-core:0.15")

    // JSON for state serialization (in production)
    implementation("com.google.code.gson:gson:2.10.1")

    // Logging
    implementation("org.slf4j:slf4j-api:2.0.9")
    implementation("ch.qos.logback:logback-classic:1.4.11")
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(17)
}

// Task to run the demo
tasks.register<JavaExec>("runDemo") {
    group = "application"
    description = "Run the Trade Boxer demo"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("demo.DemoMainKt")
}
