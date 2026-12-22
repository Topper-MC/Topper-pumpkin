import java.io.File
import java.net.URI

plugins {
    java
    id("org.pumpkinmc.plugin.java") version "0.2.0"
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform("me.hsgamer:topper-bom:4.25.0"))
    implementation("me.hsgamer:topper-template-top-player-number")
    implementation("me.hsgamer:topper-agent-storage")
    implementation("me.hsgamer:topper-storage-flat-converter")
    implementation("me.hsgamer:topper-template-snapshot-display-line")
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
val wbj = file("build/tools/wit-bindgen-java/0.1.2/bin/wit-bindgen-java")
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

val generateWasiBindings = tasks.register<Exec>("generateWasiBindings") {
    group = "build setup"
    description = "Generates Java bindings for the pumpkin world plus wasi:filesystem."
    dependsOn(prepareWasiWit, "installWitBindgenJava")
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
    dependsOn("compileTeaVmWasm", "installWitBindgenJava")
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
}
