pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository {
                ivy {
                    url = uri("https://raw.githubusercontent.com/Nothing-Developer-Programme/Glyph-Developer-Kit/8ee807a9312a640b0d43051450924e3446bc1d78/sdk/")
                    patternLayout { artifact("[artifact]-[revision].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("com.nothing.ketchum") }
        }
    }
}
rootProject.name = "Morse"
