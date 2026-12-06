plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

/* 2.9.9：阅闻 Room 的注解处理器。插件实现由根 build.gradle.kts 的 buildscript
   classpath 提供（见那里的注释），这里只负责「应用」它。 */
apply(plugin = "org.jetbrains.kotlin.kapt")

android {
    namespace = "xyz.yihaozhan.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "xyz.yihaozhan.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 58
        versionName = "2.9.17"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            /* 用 debug 签名，方便小宝直接装（个人用，不上架商店） */
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        /* 2.9.9：阅读器要读 BuildConfig.VERSION_NAME 显示版本 */
        buildConfig = true
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    /* ===== 2.9.9：阅闻（RSS 阅读器）搬入所需的依赖 ===== */
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    /* 本地库：文章 / 笔记 / 稍后读 / 订阅源 */
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    /* apply(plugin=) 方式不会生成 kapt(...) 类型安全访问器，用字符串配置名添加 */
    add("kapt", "androidx.room:room-compiler:2.6.1")

    /* 阅读器偏好（DataStore）与后台刷新（WorkManager） */
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    /* 正文抽取：Readability4J + jsoup（Firefox 阅读模式同款思路） */
    implementation("net.dankito.readability4j:readability4j:1.0.8")
    implementation("org.jsoup:jsoup:1.16.2")
    implementation("org.slf4j:slf4j-nop:1.7.36")

    /* 文章配图 */
    implementation("io.coil-kt:coil-compose:2.6.0")

    /* 朗读通知条用 MediaStyle */
    implementation("androidx.media:media:1.7.0")
}
