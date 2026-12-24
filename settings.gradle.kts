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

rootProject.name = "SafeScan"
include(":app")
include(":core:database")
include(":scanner:hash")
include(":scanner:detection")
include(":scanner:scan")
include(":scanner:permissions")
