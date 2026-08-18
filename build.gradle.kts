plugins {
    java
    id("org.springframework.boot") version "4.1.0"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.fitness"
version = "0.1.0-SNAPSHOT"
description = "Fitness modular monolith"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(26)
    }
}

repositories {
    mavenCentral()
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.modulith:spring-modulith-bom:2.1.0")
        // The object store of docs/11 §11.4. One BOM so the S3 client and its presigner, which have
        // to agree on the signing implementation, can never drift apart.
        mavenBom("software.amazon.awssdk:bom:2.53.1")
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.modulith:spring-modulith-starter-jdbc")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.0.3")
    implementation("org.jspecify:jspecify:1.0.0")

    // The object store of docs/11 §11.4. The presigner is what makes an upload link short-lived,
    // and it has to share a signing implementation with the client, hence the BOM above.
    implementation("software.amazon.awssdk:s3")
    implementation("software.amazon.awssdk:apache-client")

    runtimeOnly("org.springframework.modulith:spring-modulith-runtime")

    // Boot 4 split autoconfiguration into per-technology modules: flyway-core is the migration
    // engine, spring-boot-flyway is what makes Boot run it on startup. Without the second one
    // nothing reads spring.flyway.*, ModuleMigrationCallback never fires, and the application
    // cannot start against an empty database because ddl-auto is validate.
    implementation("org.springframework.boot:spring-boot-flyway")
    implementation("org.flywaydb:flyway-core")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    developmentOnly("org.springframework.boot:spring-boot-docker-compose")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    // Compile-time boilerplate reduction required by the Step 2 exercise conventions.
    // 1.18.46 is pinned because it is the first project-approved Java 26 processor.
    compileOnly("org.projectlombok:lombok:1.18.46")
    annotationProcessor("org.projectlombok:lombok:1.18.46")
    testCompileOnly("org.projectlombok:lombok:1.18.46")
    testAnnotationProcessor("org.projectlombok:lombok:1.18.46")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // Spring Boot 4 separates MVC test slices from the general test starter.
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    // A pre-signed link is signed arithmetic: a fake object store would accept whatever this
    // application produced, including a signature the real thing rejects. MinIO is the closest
    // local stand-in for S3 (docs/11 §11.4).
    testImplementation("org.testcontainers:testcontainers-minio")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// A source set already owns src/<name>/java and src/<name>/resources by convention. Naming them
// again registers each directory twice, which made processIntegrationTestResources fail on every
// file it found there.
val integrationTest by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += output + compileClasspath
}

configurations[integrationTest.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[integrationTest.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

val integrationTestTask = tasks.register<Test>("integrationTest") {
    description = "Runs integration tests."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = integrationTest.output.classesDirs
    classpath = integrationTest.runtimeClasspath
    shouldRunAfter(tasks.test)
}

tasks.check {
    dependsOn(integrationTestTask)
}

/**
 * Reads .env into the run environment so `./gradlew bootRun` is genuinely one command.
 *
 * docs/28 §28.1: the application is configured purely by environment variables. Spring does not read
 * a .env file by itself, so without this somebody has to export fifteen variables by hand before
 * every run — exactly the "and also change this line" step the setup is meant to remove.
 *
 * A variable already present in the real environment wins, so CI and production are unaffected.
 */
fun dotEnv(): Map<String, String> {
    val file = rootProject.file(".env")
    if (!file.exists()) {
        return emptyMap()
    }
    return file.readLines()
        .map { it.trim() }
        .filter { line -> line.isNotEmpty() && !line.startsWith("#") && line.contains("=") }
        .associate { line ->
            val separator = line.indexOf('=')
            line.substring(0, separator).trim() to
                line.substring(separator + 1).trim().removeSurrounding("\"")
        }
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    dotEnv().forEach { (key, value) ->
        if (System.getenv(key) == null) {
            environment(key, value)
        }
    }
    // docs/28 §28.5: two profiles, dev and prod. Fall back to dev only when nothing has said
    // otherwise — including .env, which is where the answer normally comes from.
    val declaredProfile = System.getProperty("spring.profiles.active")
        ?: System.getenv("SPRING_PROFILES_ACTIVE").takeUnless { it.isNullOrBlank() }
        ?: dotEnv()["SPRING_PROFILES_ACTIVE"]?.takeUnless { it.isBlank() }
    if (declaredProfile == null) {
        systemProperty("spring.profiles.active", "dev")
    }
}
