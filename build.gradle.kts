plugins {
    id("java")
}

group = "org.kgmm"
version = "1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.xerial:sqlite-jdbc:3.49.1.0")
    implementation("org.slf4j:slf4j-api:2.0.17")
    implementation("ch.qos.logback:logback-classic:1.5.18")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<JavaExec>("runServer") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.kgmm.server.CalendarServer")
    standardInput = System.`in`
}

tasks.register<JavaExec>("runClient") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.kgmm.client.UserClient")
    standardInput = System.`in`
}

tasks.register<JavaExec>("runAdmin") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.kgmm.client.AdminClient")
    standardInput = System.`in`
}

tasks.register<JavaExec>("runStressTest") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.kgmm.client.StressTest")
}