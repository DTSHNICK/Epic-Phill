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
rootProject.name = "EpicMoment"
include(":app")

// Несправжній YouTube Music для перевірки на емуляторі, у застосунок не входить
include(":fakemusic")
project(":fakemusic").projectDir = file("ci/fakemusic")
