import java.io.File
import java.net.URI

plugins {
    java
    id("org.pumpkinmc.plugin.java") version "0.2.0"
}

repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation(platform("me.hsgamer:topper-bom:4.25.2"))
    implementation("me.hsgamer:topper-template-top-player-number")
    implementation("me.hsgamer:topper-agent-storage")
    implementation("me.hsgamer:topper-storage-flat-converter")
    implementation("me.hsgamer:topper-template-snapshot-display-line")
    implementation("me.hsgamer:topper-query-forward")
    implementation("com.grack:nanojson:1.10")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

pumpkin {
    apiVersion.set("0.2.0")
    pluginClass.set("me.hsgamer.topper.pumpkin.TopperPlugin")
}

val wasmtimeWasiVersion = "51.0.2"
val witBindgenJavaRepo = "HSGamer/wit-bindgen-java"
val witBindgenJavaRef = "1bd013e895bcfbd70b4ce69db8193601414170bc"
val witBindgenJavaSuffix =
    if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) ".exe" else ""
val witBindgenJavaBuildDir = layout.buildDirectory.dir("tools/wit-bindgen-java-fork")
val wbj = witBindgenJavaBuildDir.get().file("bin/wit-bindgen-java$witBindgenJavaSuffix").asFile
val sdkWitDir = layout.buildDirectory.dir("generated/pumpkin-wit/v0.2")
val witAugDir = layout.buildDirectory.dir("wasi-wit")
val wasiBindingsDir = layout.buildDirectory.dir("generated/wasi-java")

val prepareWasiWit = tasks.register("prepareWasiWit") {
    group = "build setup"
    description = "Adds wasi:filesystem imports to the SDK WIT snapshot in build/wasi-wit (nothing checked in)."
    dependsOn("unpackPumpkinWit")
    inputs.dir(sdkWitDir)
    inputs.property("wasmtimeWasiVersion", wasmtimeWasiVersion)
    outputs.dir(witAugDir)
    doFirst {
        val outDir = witAugDir.get().asFile
        project.delete(outDir)
        sdkWitDir.get().asFile.copyRecursively(outDir, overwrite = true)

        val depsDir = File(outDir, "deps").apply { mkdirs() }
        val baseUrl = "https://raw.githubusercontent.com/bytecodealliance/wasmtime/v$wasmtimeWasiVersion/crates/wasi/src/p3/wit/deps"
        for (name in listOf("filesystem.wit", "clocks.wit")) {
            val url = URI("$baseUrl/$name").toURL()
            url.openStream().use { input ->
                File(depsDir, name).outputStream().use { output -> input.copyTo(output) }
            }
        }

        val pluginWit = File(outDir, "plugin.wit")
        val text = pluginWit.readText()
        val anchor = "    import gametest;"
        check(text.contains(anchor)) { "Unexpected plugin.wit: anchor '$anchor' not found" }
        pluginWit.writeText(
            text.replace(
                anchor,
                anchor + "\n    import wasi:filesystem/types@0.3.0;\n    import wasi:filesystem/preopens@0.3.0;",
            ),
        )
    }
}

val buildWitBindgenJava = tasks.register("buildWitBindgenJava") {
    group = "build setup"
    description = "Downloads and builds the pinned forked wit-bindgen-java executable."
    inputs.property("repo", witBindgenJavaRepo)
    inputs.property("ref", witBindgenJavaRef)
    outputs.file(wbj)
    doLast {
        val rootDir = witBindgenJavaBuildDir.get().asFile
        val sourceDir = File(rootDir, "source")
        val targetDir = File(rootDir, "target")
        val archive = File(rootDir, "source.tar.gz")
        rootDir.mkdirs()
        project.delete(sourceDir, targetDir, archive)

        val url = URI("https://github.com/$witBindgenJavaRepo/archive/$witBindgenJavaRef.tar.gz").toURL()
        url.openStream().use { input -> archive.outputStream().use { output -> input.copyTo(output) } }
        project.copy {
            from(project.tarTree(project.resources.gzip(archive)))
            into(sourceDir)
        }

        val crateDir = sourceDir.walkTopDown()
            .firstOrNull { it.isFile && it.name == "Cargo.toml" }
            ?.parentFile
            ?: error("Downloaded wit-bindgen-java archive did not contain Cargo.toml")
        val cargo = ProcessBuilder(
            "cargo",
            "build",
            "--release",
            "--manifest-path",
            File(crateDir, "Cargo.toml").absolutePath,
        )
            .directory(crateDir)
            .inheritIO()
            .apply { environment()["CARGO_TARGET_DIR"] = targetDir.absolutePath }
            .start()
        check(cargo.waitFor() == 0) { "Failed to build forked wit-bindgen-java from source" }

        val built = File(targetDir, "release/wit-bindgen-java$witBindgenJavaSuffix")
        check(built.isFile) { "Cargo did not produce ${built.absolutePath}" }
        wbj.parentFile.mkdirs()
        built.copyTo(wbj, overwrite = true)
        wbj.setExecutable(true)
    }
}

val generateWasiBindings = tasks.register<Exec>("generateWasiBindings") {
    group = "build setup"
    description = "Generates Java bindings for the pumpkin world plus wasi:filesystem."
    dependsOn(prepareWasiWit, buildWitBindgenJava)
    inputs.dir(witAugDir)
    outputs.dir(wasiBindingsDir)
    executable(wbj.absolutePath)
    args(
        "generate",
        witAugDir.get().asFile.absolutePath,
        "--chainable-methods",
        "pumpkin:plugin/command@0.2.1#command,pumpkin:plugin/command@0.2.1#command-node,pumpkin:plugin/text@0.2.1#text-component",
        "--out-dir",
        wasiBindingsDir.get().asFile.absolutePath,
    )
    doFirst {
        project.delete(wasiBindingsDir)
    }
}

sourceSets {
    named("main") {
        java.srcDir(wasiBindingsDir)
    }
}

tasks.named<JavaCompile>("compileJava") {
    dependsOn(generateWasiBindings)
}

val assemblePluginWasi = tasks.register<Exec>("assemblePluginWasi") {
    group = "build"
    description = "Componentizes the TeaVM output using the WIT world with wasi:filesystem imports."
    dependsOn("compileTeaVmWasm", buildWitBindgenJava)
    inputs.file("build/intermediates/pumpkin-wasm/classes.wasm")
    inputs.dir(witAugDir)
    outputs.file("build/topper-pumpkin.wasm")
    executable(wbj.absolutePath)
    args(
        "componentize",
        "build/intermediates/pumpkin-wasm/classes.wasm",
        "--wit", witAugDir.get().asFile.absolutePath,
        "--world", "plugin",
        "-o", file("build/topper-pumpkin.wasm").absolutePath,
    )
}

tasks.named("assemble") {
    dependsOn(assemblePluginWasi)
}

afterEvaluate {
    tasks.named("assemblePlugin") {
        enabled = false
    }
    tasks.named("installWitBindgenJava") {
        enabled = false
    }
}
