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

rootProject.name = "FossNotes"

include(
    ":app",
    ":core:model",
    ":core:proto",
    ":core:database",
    ":core:designsystem",
    ":core:sync",
    ":engine:ink",
    ":engine:canvas",
    ":engine:pdf",
    ":feature:library",
    ":feature:editor",
)
