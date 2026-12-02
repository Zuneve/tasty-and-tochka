plugins {
    kotlin("jvm") version "2.3.21" apply false
    kotlin("plugin.spring") version "2.3.21" apply false
    id("org.springframework.boot") version "4.1.1" apply false
    id("io.spring.dependency-management") version "1.1.7" apply false
    id("com.google.protobuf") version "0.9.6" apply false
    id("org.jlleitschuh.gradle.ktlint") version "14.0.1" apply false
}

allprojects {
    group = "ru.gusev"
    version = "0.0.1-SNAPSHOT"

    repositories {
        mavenCentral()
    }

    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    val generated = layout.buildDirectory.dir("generated")
    extensions.configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
        filter { exclude { it.file.toPath().startsWith(generated.get().asFile.toPath()) } }
    }
}

val grpcVersion = libs.versions.grpc.get()

configure(listOf(project(":catalog"), project(":ordering"))) {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "org.jetbrains.kotlin.plugin.spring")
    apply(plugin = "org.springframework.boot")
    apply(plugin = "io.spring.dependency-management")

    dependencies {
        "implementation"(project(":http-common"))
        "implementation"(project(":contracts"))
        "implementation"("io.grpc:grpc-netty-shaded:$grpcVersion")
        "implementation"("org.jetbrains.kotlinx:kotlinx-coroutines-reactor")
        "implementation"("org.springframework.boot:spring-boot-starter-data-r2dbc")
        "implementation"("org.springframework.boot:spring-boot-starter-actuator")
        "implementation"("org.springframework.boot:spring-boot-starter-liquibase")
        "implementation"("org.springframework.boot:spring-boot-starter-validation")
        "implementation"("org.springframework.boot:spring-boot-starter-webflux")
        "implementation"("org.jetbrains.kotlin:kotlin-reflect")
        "implementation"("tools.jackson.module:jackson-module-kotlin")
        "runtimeOnly"("org.postgresql:postgresql")
        "runtimeOnly"("org.postgresql:r2dbc-postgresql")
        "testImplementation"("org.junit.jupiter:junit-jupiter")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }

    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        jvmToolchain(21)
        compilerOptions.freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
    }
    tasks.withType<Test>().configureEach { useJUnitPlatform() }
    tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
        archiveFileName.set("${project.name}.jar")
    }
}
