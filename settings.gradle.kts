pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    maven { url = uri("https://www.jitpack.io") }
  }
}

rootProject.name = "Panda Clone"

include(":app")
// Motor de instancias virtuales Blacks-BlackBox (cada instancia = usuario virtual separado)
include(":BlackBox")
project(":BlackBox").projectDir = file("BlackBox/Bcore")
include(":black-reflection")
project(":black-reflection").projectDir = file("BlackBox/black-reflection")
include(":compiler")
project(":compiler").projectDir = file("BlackBox/compiler")
