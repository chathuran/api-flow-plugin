plugins {
    id("java")
    id("org.jetbrains.intellij") version "1.17.4"
    listOf("java", "Kotlin", "Spring")
}

group = "com.chatdan.flowvisualizer"
version = "1.0.0"

sourceSets {
    main {
        java {
            setSrcDirs(listOf("src/main/java"))
        }
        resources {
            setSrcDirs(listOf("src/main/resources"))
        }
    }
}

repositories {
    mavenCentral()
}

// Configure Java compatibility
java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

// Configure the IntelliJ Plugin
intellij {
    pluginName = "Spring Boot Flow Visualizer"
    version.set("2023.2.5") // Target IDE version
    type.set("IC") // IntelliJ Community Edition
    plugins.set(listOf("com.intellij.java")) // Add Java plugin dependency
    updateSinceUntilBuild = true
}

tasks {
    patchPluginXml {
        sinceBuild.set("232")
        untilBuild.set("242.*")
    }
    
    signPlugin {
        certificateChain.set("")
        privateKey.set("")
        password.set("")
    }

    publishPlugin {
        token.set("")
    }

    buildSearchableOptions{
        enabled = false
    }
}
