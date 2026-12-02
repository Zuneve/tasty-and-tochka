plugins {
    `java-library`
    kotlin("jvm")
}

kotlin { jvmToolchain(21) }

dependencies {
    api(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    api("org.springframework:spring-web")
    implementation("org.springframework:spring-context")
    implementation("org.slf4j:slf4j-api")
}
