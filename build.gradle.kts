plugins {
	id("net.fabricmc.fabric-loom") version "1.17.21"
	`maven-publish`
}

val minecraftVersion: String by project
val loaderVersion: String by project
val fabricApiVersion: String by project
val jlayerVersion: String by project
val modVersion: String by project
val mavenGroup: String by project
val archivesBaseName: String by project

version = modVersion
group = mavenGroup

base {
	archivesName.set(archivesBaseName)
}

repositories {
	mavenCentral()
}

val baritoneApi by sourceSets.creating {
	java.srcDir("src/baritoneApi/java")
}

loom {
	accessWidenerPath.set(file("src/main/resources/homovore-2.accesswidener"))
}

dependencies {
	minecraft("com.mojang:minecraft:$minecraftVersion")
	implementation("net.fabricmc:fabric-loader:$loaderVersion")
	implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")

	implementation("javazoom:jlayer:$jlayerVersion")
	include("javazoom:jlayer:$jlayerVersion")
}

// Compile-only Baritone API stubs (not packaged into the mod jar)
tasks.named<JavaCompile>("compileBaritoneApiJava") {
	classpath += configurations.compileClasspath.get()
}

tasks.named<JavaCompile>("compileJava") {
	dependsOn(tasks.named("compileBaritoneApiJava"))
	classpath += baritoneApi.output
}

tasks.processResources {
	inputs.property("version", project.version)

	filesMatching("fabric.mod.json") {
		expand(mapOf("version" to inputs.properties["version"]))
	}
}

tasks.withType<JavaCompile>().configureEach {
	options.release.set(25)
	options.encoding = "UTF-8"
}

java {
	withSourcesJar()

	sourceCompatibility = JavaVersion.VERSION_25
	targetCompatibility = JavaVersion.VERSION_25
}

tasks.jar {
	inputs.property("archivesName", archivesBaseName)

	from("LICENSE") {
		rename { "${it}_$archivesBaseName" }
	}
}

publishing {
	publications {
		create<MavenPublication>("mavenJava") {
			artifactId = archivesBaseName
			from(components["java"])
		}
	}
}
