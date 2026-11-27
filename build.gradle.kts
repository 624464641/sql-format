import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType

plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.xh"
version = "1.0.6"

repositories {
    mavenLocal()
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // 优先复用本机已解压的平台包（.cache/ideaIC），避免重复下载 ~800MB
        val localIde = layout.projectDirectory.dir(".cache/ideaIC").asFile
        if (localIde.isDirectory && localIde.resolve("build.txt").isFile) {
            local(localIde)
        } else {
            create(IntelliJPlatformType.IntellijIdeaCommunity, "2024.3.7.1")
        }
    }
    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "231"
            untilBuild = provider { null }
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

// 插件字节码兼容 JDK 8+；Gradle 9 自身仍需 JDK 17 运行
tasks.withType<JavaCompile> {
    options.release.set(8)
}

tasks.withType<Test> {
    useJUnit()
}
