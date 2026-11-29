buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        /* 2.9.9：阅闻的 Room 用 kapt（不是 KSP）。这里用 classpath 方式引入 ——
           `id("org.jetbrains.kotlin.kapt") version ...` 需要从仓库拉一个 plugin marker
           （org.jetbrains.kotlin.kapt.gradle.plugin 的 pom），离线构建时解析不到；
           而 kotlin-gradle-plugin 与 kotlin-annotation-processing-gradle 本地已有，
           走 classpath 就能加载到同一个插件。 */
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.24")
    }
}

plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.24" apply false
}
