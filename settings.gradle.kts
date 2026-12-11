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
    }
}

rootProject.name = "Diemleaf"

include(":app")
include(":core:model")
include(":core:database")
include(":core:datastore")
include(":core:scheduling")
include(":core:nlp")
include(":core:interop")
include(":core:designsystem")
include(":feature:agenda")
include(":feature:calendar")
include(":feature:reminders")
include(":feature:quickadd")
include(":feature:widgets")
include(":feature:settings")
