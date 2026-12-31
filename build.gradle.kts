import com.github.benmanes.gradle.versions.updates.DependencyUpdatesTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.jlleitschuh.gradle.ktlint.reporter.ReporterType
import org.springframework.boot.gradle.plugin.SpringBootPlugin
import org.springframework.boot.gradle.tasks.buildinfo.BuildInfo
import org.springframework.boot.gradle.tasks.run.BootRun

plugins {
    id("org.springframework.boot") version "4.2.1"
    id("io.spring.dependency-management") version "1.1.7"
    id("org.jetbrains.kotlin.jvm") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.spring") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.jpa") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.allopen") version "2.4.21"
    id("org.jetbrains.kotlin.kapt") version "2.4.21"

    id("org.jlleitschuh.gradle.ktlint") version "15.0.1"
    id("dev.detekt") version "2.0.0-alpha.8"
    id("io.github.ben-manes.versions") version "0.67.0"
    id("io.github.f-cramer.jasperreports") version "0.0.4"
}

group = "de.cramer.nebenkosten"
version = providers.gradleProperty("VERSION").get()
java.sourceCompatibility = JavaVersion.toVersion(providers.gradleProperty("JAVA_VERSION").get())

allOpen {
    annotations("jakarta.persistence.Entity", "jakarta.persistence.MappedSuperclass")
}

configurations {
    compileOnly {
        extendsFrom(configurations.annotationProcessor.get())
    }
}

repositories {
    mavenCentral()
    maven(url = "http://jaspersoft.jfrog.io/artifactory/third-party-ce-artifacts/") {
        isAllowInsecureProtocol = true
    }
}

dependencies {
    implementation(enforcedPlatform("org.jetbrains.kotlin:kotlin-bom:${kotlin.coreLibrariesVersion}"))
    kapt(enforcedPlatform("org.jetbrains.kotlin:kotlin-bom:${kotlin.coreLibrariesVersion}"))
    developmentOnly(enforcedPlatform("org.jetbrains.kotlin:kotlin-bom:${kotlin.coreLibrariesVersion}"))
    implementation(enforcedPlatform(SpringBootPlugin.BOM_COORDINATES))
    kapt(enforcedPlatform(SpringBootPlugin.BOM_COORDINATES))
    developmentOnly(enforcedPlatform(SpringBootPlugin.BOM_COORDINATES))

    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")
    implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")

    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")

    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")

    implementation("org.thymeleaf.extras:thymeleaf-extras-springsecurity6")

    val jasperReportsVersion = "7.1.1"
    implementation("net.sf.jasperreports:jasperreports:$jasperReportsVersion")
    implementation("net.sf.jasperreports:jasperreports-functions:$jasperReportsVersion")
    implementation("net.sf.jasperreports:jasperreports-json:$jasperReportsVersion")
    implementation("net.sf.jasperreports:jasperreports-pdf:$jasperReportsVersion")
    jasperreportsClasspath("net.sf.jasperreports:jasperreports-jdt:$jasperReportsVersion")

    // the templates address the files without the version, the locator adds it
    runtimeOnly("org.webjars:webjars-locator-lite")
    runtimeOnly("org.webjars.npm:bootstrap:5.3.9")

    // cve mitigation
    implementation("org.apache.commons:commons-collections4:4.6.0")

    runtimeOnly("org.postgresql:postgresql")

    developmentOnly("org.springframework.boot:spring-boot-devtools")
    developmentOnly("org.springframework.boot:spring-boot-docker-compose")

    kapt("org.springframework.boot:spring-boot-configuration-processor")
    kapt("org.hibernate.orm:hibernate-processor")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-client-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Sample data and other code only needed for local development (./gradlew bootRun). It is never part of the bootJar.
val development: SourceSet = sourceSets.create("development") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

configurations[development.implementationConfigurationName].extendsFrom(configurations.implementation.get())
configurations[development.runtimeOnlyConfigurationName].extendsFrom(
    configurations.runtimeOnly.get(),
    configurations.developmentOnly.get(),
)

tasks.named<BootRun>("bootRun") {
    classpath = development.runtimeClasspath
}

tasks.withType<Test> {
    useJUnitPlatform()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(providers.gradleProperty("JAVA_VERSION").get())
    }
}

tasks.withType<KotlinCompile> {
    compilerOptions {
        freeCompilerArgs.set(listOf("-Xjsr305=strict"))
        jvmTarget.set(JvmTarget.valueOf("JVM_${providers.gradleProperty("JAVA_VERSION").get()}"))
        allWarningsAsErrors.set(true)
    }
}

tasks.withType<Jar>().configureEach {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

// Build time and commit for the footer (see AppVersion). Not with springBoot { buildInfo() }, which adds the file to the
// resources: its time changes with every build, so Gradle would run all tests every time. bootRun has no such file and
// the tests have their own one.
val gitCommit = providers.exec { commandLine("git", "rev-parse", "--short", "HEAD") }.standardOutput.asText.map { it.trim() }
val gitChanges = providers.exec { commandLine("git", "status", "--porcelain", "--untracked-files=no") }.standardOutput.asText
    .map { it.isNotBlank() }
val jarBuildInfo = tasks.register<BuildInfo>("jarBuildInfo") {
    description = "Writes build time and commit for the jar."
    destinationDir = layout.buildDirectory.dir("jar-build-info")
    properties {
        additional.put("commit", gitCommit.zip(gitChanges) { commit, changed -> if (changed) "$commit+" else commit })
    }
}

tasks.bootJar {
    // the task itself writes the file to META-INF
    from(jarBuildInfo) { into("BOOT-INF/classes") }
}

tasks.bootBuildImage {
    val image = "ghcr.io/f-cramer/mietnebenkosten"
    imageName = "$image:latest"
    // set by the GitHub workflow, so that every published image can also be referenced by its commit
    providers.environmentVariable("IMAGE_REVISION").orNull?.let { tags.add("$image:sha-$it") }
    // JasperReports needs freetype, fontconfig and fonts, which the tiny run image of the default builder lacks
    builder = "paketobuildpacks/ubuntu-resolute-builder"
    // the image has a shell but no curl, the health checker adds /workspace/health-check that requests THC_PATH
    buildpacks = listOf("urn:cnb:builder:paketo-buildpacks/java", "docker.io/paketobuildpacks/health-checker:latest")
    environment.put("BP_HEALTH_CHECKER_ENABLED", "true")
    // the reports format some dates with the JVM default locale, which would be English in the image otherwise
    environment.put("BPE_DELIM_JAVA_TOOL_OPTIONS", " ")
    environment.put("BPE_APPEND_JAVA_TOOL_OPTIONS", "-Duser.language=de -Duser.country=DE")
    docker {
        publishRegistry {
            username = providers.environmentVariable("REGISTRY_USERNAME")
            password = providers.environmentVariable("REGISTRY_PASSWORD")
        }
    }
}

tasks.withType<Wrapper> {
    gradleVersion = project.extra["WRAPPER_VERSION"] as String
}

tasks.named<DependencyUpdatesTask>("dependencyUpdates").configure {
    gradleReleaseChannel = "current"

    val ignoredVersions = listOf("rc", "beta", "-m")
    val managedVersions = configurations["compileClasspath"].allDependencyConstraints
        .map { "${it.group}:${it.name}" }
        .toSet() +
        setOf("io.github.oshai:kotlin-logging")

    rejectVersionIf {
        if (ignoredVersions.any { candidate.version.lowercase().contains(it) }) {
            return@rejectVersionIf true
        }
        // not in ignoredVersions, because detekt is only available as an alpha version
        if (candidate.group == "org.webjars.npm" && candidate.version.contains("alpha")) {
            return@rejectVersionIf true
        }

        val dependency = "${candidate.group}:${candidate.module}"
        dependency in managedVersions
    }
}

val checkGradleWrapperVersion: TaskProvider<Task> = tasks.register("checkGradleWrapperVersion") {
    val propertiesVersion = GradleVersion.version(project.extra["WRAPPER_VERSION"] as String)
    doFirst {
        val currentVersion = GradleVersion.current()
        if (currentVersion != propertiesVersion) {
            throw GradleException("current gradle wrapper version (${currentVersion.version}) does not match property WRAPPER_VERSION (${propertiesVersion.version})")
        }
    }
}
tasks.named("check").configure {
    dependsOn(checkGradleWrapperVersion)
    // the default detekt task only covers src/main and src/test
    dependsOn(development.classesTaskName, "detektDevelopmentSourceSet")
}

ktlint {
    version.set(project.extra["KTLINT_VERSION"] as String)
    enableExperimentalRules.set(true)
    additionalEditorconfig.putAll(
        mapOf(
            "ktlint_code_style" to "intellij_idea",
            "ktlint_standard_function-signature" to "disabled",
            "ktlint_standard_function-expression" to "disabled",
            "ktlint_standard_blank-line-between-when-conditions" to "disabled",
        ),
    )
    reporters {
        reporter(ReporterType.PLAIN)
        reporter(ReporterType.HTML)
        reporter(ReporterType.CHECKSTYLE)
    }
}

detekt {
    buildUponDefaultConfig = true
    config.from(".config/detekt.yml")
}

jasperreports {
    classpath.from(configurations.compileClasspath)
}

tasks.processResources {
    dependsOn(tasks.compileAllReports)
}

sourceSets.main {
    resources.srcDir(jasperreports.outDir)
}
