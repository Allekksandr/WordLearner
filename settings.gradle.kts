pluginManagement {
    repositories {
        // Google должен быть ПЕРВЫМ для Android-плагинов
        google()
        mavenCentral()
        gradlePluginPortal()

        // Зеркала как запасные
        maven { url = uri("https://maven.yandex.ru/repository/central/") }
        maven { url = uri("https://maven.vk.company/repository/maven-releases/") }
    }
}

dependencyResolutionManagement {
    // Запрещаем объявлять репозитории в build.gradle.kts модулей
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()

        // Зеркала как запасные
        maven { url = uri("https://maven.yandex.ru/repository/central/") }
        maven { url = uri("https://maven.yandex.ru/repository/google/") }
    }
}

rootProject.name = "WordLearner"
include(":app")