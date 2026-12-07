pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "CodeRing"

include(":app")

run {
    val localProperties = file("local.properties")
    if (!localProperties.exists()) {
        val candidate = System.getenv("ANDROID_HOME")?.takeIf { it.isNotBlank() }
            ?: System.getenv("ANDROID_SDK_ROOT")?.takeIf { it.isNotBlank() }
            ?: throw org.gradle.api.GradleException("Android SDK 未找到：请设置 ANDROID_HOME，或创建 local.properties 写入 sdk.dir=…")
        localProperties.writeText("sdk.dir=" + candidate.replace('\\', '/') + "\n")
    }
}
