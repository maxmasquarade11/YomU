pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    versionCatalogs {
        create("androidx") {
            from(files("gradle/androidx.versions.toml"))
        }
        create("compose") {
            from(files("gradle/compose.versions.toml"))
        }
        create("kotlinx") {
            from(files("gradle/kotlinx.versions.toml"))
        }
    }
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.tachiyomiorg")
                includeGroup("com.github.null2264")
                includeGroup("com.github.CarlosEsco")
                includeGroup("com.github.chrisbanes")
                includeGroup("com.github.PhilJay")
                includeGroup("com.github.gpanther")
                includeGroup("com.github.requery")
                includeGroup("com.github.zhanghai.quickjs-java")
                includeGroup("com.github.ChuckerTeam.Chucker")
            }
        }
        maven("https://plugins.gradle.org/m2/")
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "YomU"
include(":app")
include(":core")
include(":data")
include(":domain")
include(":i18n")
include(":presentation:core")
//include(":presentation:widget")
include(":source:api")
