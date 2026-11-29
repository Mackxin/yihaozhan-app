pluginManagement {
    repositories {
        /* 2.9.9：阅闻搬入带来一批新依赖（Room / Coil / jsoup / readability4j…）。
           这台机器上没有它们的缓存，走腾讯云镜像比直连 google / mavenCentral 稳得多。 */
        maven { url = uri("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/") }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/") }
        google()
        mavenCentral()
    }
}

rootProject.name = "壹号栈"
include(":app")
