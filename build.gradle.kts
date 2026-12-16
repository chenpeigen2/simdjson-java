import org.gradle.external.javadoc.StandardJavadocDocletOptions
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    java
    `java-library`
    kotlin("jvm") version "2.2.21"
}

group = "org.simdjson"
version = "0.1.1"

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
    withJavadocJar()
    withSourcesJar()
}

tasks.javadoc {
    classpath = sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        locale = "en_US"
        jFlags("-Duser.language=en", "-Duser.country=US")
        addBooleanOption("Xdoclint:none", true)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // Used by the comparison benchmark (Benchmark.java in src/test); not shipped in the main jar.
    testImplementation("com.google.code.gson:gson:2.13.2")
    testImplementation("com.alibaba.fastjson2:fastjson2:2.0.66")
    testImplementation("com.fasterxml.jackson.core:jackson-databind:2.22.4")
}

// ---------------------------------------------------------------------------
// Native baseline (upstream simdjson amalgamated singleheader + C wrapper)
// ---------------------------------------------------------------------------

val simdjsonRev = "a84b977"
val simdjsonVersion = "5.4.1"
val vendorDir = layout.projectDirectory.dir("vendor/simdjson")
val singleheader = vendorDir.dir("singleheader")
val nativeOutDir = layout.buildDirectory.dir("native")
val nativeLibFileName = System.mapLibraryName("simdjson_ffi")
val nativeLib = nativeOutDir.map { it.file(nativeLibFileName) }
val isMac = System.getProperty("os.name").lowercase().contains("mac")

fun runCommand(command: List<String>) {
    val process = ProcessBuilder(command).inheritIO().start()
    val exit = process.waitFor()
    if (exit != 0) {
        throw GradleException("Command failed (exit $exit): ${command.joinToString(" ")}")
    }
}

val fetchSimdjson by tasks.registering {
    description = "Clone the pinned upstream simdjson checkout when vendor/simdjson is absent"
    outputs.dir(singleheader)
    doLast {
        if (!singleheader.asFile.isDirectory) {
            val target = vendorDir.asFile
            target.parentFile.mkdirs()
            runCommand(listOf("git", "clone", "-q", "https://github.com/simdjson/simdjson.git", target.absolutePath))
            runCommand(listOf("git", "-C", target.absolutePath, "checkout", "-q", simdjsonRev))
        }
    }
}

val buildNative by tasks.registering {
    group = "build"
    description = "Compile the C wrapper against upstream simdjson into build/native"
    dependsOn(fetchSimdjson)
    inputs.files(
        layout.projectDirectory.file("native/simdjson_ffi.cpp"),
        layout.projectDirectory.file("native/simdjson_ffi.h"),
        singleheader.file("simdjson.cpp"),
        singleheader.file("simdjson.h"),
    )
    outputs.file(nativeLib)
    doLast {
        val header = singleheader.file("simdjson.h").asFile.readText()
        val actualVersion = Regex("#define SIMDJSON_VERSION \"([^\"]+)\"")
            .find(header)?.groupValues?.get(1)
        if (actualVersion != simdjsonVersion) {
            throw GradleException(
                "vendor/simdjson is version $actualVersion but build.gradle.kts pins $simdjsonVersion. " +
                    "Run ./scripts/update-native.sh to sync the pinned revision and version."
            )
        }
        val output = nativeLib.get().asFile
        output.parentFile.mkdirs()
        val command = mutableListOf(
            "clang++", "-O3", "-std=c++17", "-fPIC",
            if (isMac) "-dynamiclib" else "-shared",
            "-I${singleheader.asFile.absolutePath}",
            layout.projectDirectory.file("native/simdjson_ffi.cpp").asFile.absolutePath,
            singleheader.file("simdjson.cpp").asFile.absolutePath,
            "-o", output.absolutePath,
        )
        runCommand(command)
    }
}

tasks.test {
    dependsOn(buildNative)
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("simdjson.ffm.library", nativeLib.get().asFile.absolutePath)
}

// ---------------------------------------------------------------------------
// Dataset + throughput comparison: ./gradlew bench [-Pfile=...] [-Pn=100] [-Precords=10000]
// ---------------------------------------------------------------------------

val datasetFile = layout.buildDirectory.file("dataset/bench.json")

val generateDataset by tasks.registering {
    group = "verification"
    description = "Generate the deterministic synthetic benchmark dataset"
    val records = providers.gradleProperty("records").orElse("10000")
    inputs.file(layout.projectDirectory.file("scripts/generate_dataset.py"))
    inputs.property("records", records)
    outputs.file(datasetFile)
    doLast {
        val output = datasetFile.get().asFile
        output.parentFile.mkdirs()
        runCommand(listOf(
            "python3",
            layout.projectDirectory.file("scripts/generate_dataset.py").asFile.absolutePath,
            output.absolutePath,
            records.get(),
            "42",
        ))
    }
}

tasks.register<JavaExec>("bench") {
    group = "verification"
    description = "Compare parse throughput: simdjson-ffm vs Gson, fastjson2 and Jackson"
    dependsOn(buildNative, generateDataset, tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("org.simdjson.ffm.Benchmark")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("simdjson.ffm.library", nativeLib.get().asFile.absolutePath)
    args(
        providers.gradleProperty("file").orElse(datasetFile.get().asFile.absolutePath).get(),
        providers.gradleProperty("n").orElse("100").get(),
    )
}
