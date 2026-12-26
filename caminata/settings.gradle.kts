pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
        mavenCentral()
    }
}
rootProject.name = "caminata"
include(":nucleo")
// La app necesita el SDK de Android; la lógica (:nucleo) se prueba sin él: gradle -PsinApp :nucleo:test
if (!providers.gradleProperty("sinApp").isPresent) include(":app")
