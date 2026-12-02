plugins {
    java
}

group = "com.anarkysmp"
version = "1.0.0"

repositories {
    maven("https://papermc.io")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.258-stable")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}
