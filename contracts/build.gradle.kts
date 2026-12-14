import com.google.protobuf.gradle.id

plugins {
    `java-library`
    kotlin("jvm")
    id("com.google.protobuf")
}

kotlin { jvmToolchain(21) }

val grpcVersion = libs.versions.grpc.get()
val grpcKotlinVersion = "1.4.3"
val protobufVersion = "4.33.1"

dependencies {
    api("io.grpc:grpc-protobuf:$grpcVersion")
    api("io.grpc:grpc-stub:$grpcVersion")
    api("io.grpc:grpc-kotlin-stub:$grpcKotlinVersion")
    api("com.google.protobuf:protobuf-java:$protobufVersion")
    compileOnly("javax.annotation:javax.annotation-api:1.3.2")
}

protobuf {
    protoc { artifact = "com.google.protobuf:protoc:$protobufVersion" }
    plugins {
        id("grpc") { artifact = "io.grpc:protoc-gen-grpc-java:$grpcVersion" }
        id("grpckt") { artifact = "io.grpc:protoc-gen-grpc-kotlin:$grpcKotlinVersion:jdk8@jar" }
    }
    generateProtoTasks {
        all().configureEach {
            plugins {
                id("grpc")
                id("grpckt")
            }
        }
    }
}

tasks.named("compileKotlin") { dependsOn("generateProto") }
kotlin.sourceSets.main { kotlin.srcDir(layout.buildDirectory.dir("generated/sources/proto/main/grpckt")) }
