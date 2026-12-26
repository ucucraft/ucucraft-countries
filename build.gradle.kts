plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.0.2"
}

group = project.property("group") as String
version = project.property("version") as String

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://repo.mikeprimm.com/")
}

val withTitles = file("../ucucraft-titles").isDirectory
if (!withTitles) {
    sourceSets.main {
        java.exclude("**/title/CountryAreaProvider.java", "**/title/TitlesHook.java")
        resources.exclude("META-INF/services/com.ucucraft.countries.title.TitleIntegration")
    }
}

val titlesPlugin: Configuration by configurations.creating

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.4.1.build.90-beta")
    compileOnly("me.clip:placeholderapi:2.11.6")
    compileOnly("us.dynmap:dynmap-api:3.4-beta-3@jar")
    // Netty ships inside the Paper server; the menu pack is served on the game port through it
    compileOnly("io.netty:netty-transport:4.2.19.Final")
    testImplementation("io.netty:netty-transport:4.2.19.Final")
    testImplementation("io.papermc.paper:paper-api:26.4.1.build.90-beta")
    testImplementation(platform("org.junit:junit-bom:5.11.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    if (withTitles) {
        compileOnly("com.ucucraft:ucucraft-titles:1.0.0")
        titlesPlugin("com.ucucraft:ucucraft-titles:1.0.0")
    }
}

tasks {
    test {
        useJUnitPlatform()
        // Menu previews (PNG) land here; refresh the golden snapshots with -Pui.updateGolden
        systemProperty("ui.previewDir", layout.buildDirectory.dir("ui-previews").get().asFile.absolutePath)
        systemProperty("ui.goldenDir", file("src/test/resources/ui-golden").absolutePath)
        systemProperty("ui.updateGolden", project.hasProperty("ui.updateGolden").toString())
        systemProperty("java.awt.headless", "true")
        testLogging {
            events("failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            showStandardStreams = false
        }
    }

    processResources {
        val props = mapOf("version" to version)
        inputs.properties(props)
        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    runServer {
        minecraftVersion("26.4.1")
        pluginJars.from(titlesPlugin)
    }
}

val countriesDialogs by tasks.registering(Zip::class) {
    from("datapack")
    archiveFileName.set("countries-dialogs.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
}
tasks.assemble { dependsOn(countriesDialogs) }
