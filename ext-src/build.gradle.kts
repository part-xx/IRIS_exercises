plugins {
    java
}

repositories {
    mavenCentral()
}

// Compile against the Arend extension API bundled inside the project's CLI jar.
// `compileOnly` because the CLI provides these classes at runtime via its
// parent classloader (see arend.yaml: extensionsDir / extensionMainClass).
dependencies {
    compileOnly(files("../cli-1.11.0-full.jar"))
    compileOnly("org.jetbrains:annotations:24.0.0")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.compileJava {
    options.encoding = "UTF-8"
}

// Mirror compiled classes into ../ext/ so the Arend CLI/IDE can load them.
val extDir = rootProject.projectDir.resolve("../ext")
tasks.register<Sync>("syncExt") {
    group = "build"
    description = "Copy compiled extension classes into ../ext for the Arend CLI/IDE."
    dependsOn(tasks.compileJava)
    from(layout.buildDirectory.dir("classes/java/main"))
    into(extDir)
}

tasks.named("build") {
    dependsOn("syncExt")
}
