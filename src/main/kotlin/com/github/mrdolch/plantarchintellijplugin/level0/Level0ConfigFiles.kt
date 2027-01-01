package com.github.mrdolch.plantarchintellijplugin.level0

import java.nio.file.Files
import java.nio.file.Path

/** Locates production application config files, ignoring test profiles. */
internal object Level0ConfigFiles {
  private val configExtensions = setOf("properties", "yml", "yaml")

  fun applicationConfigFiles(baseDir: Path): List<Path> {
    val resources = baseDir.resolve("src/main/resources")
    if (!Files.isDirectory(resources)) return emptyList()
    return Files.walk(resources).use { stream ->
      stream
        .filter { Files.isRegularFile(it) }
        .filter { isProductionApplicationConfig(it.fileName.toString()) }
        .sorted()
        .toList()
    }
  }

  fun isProductionApplicationConfig(fileName: String): Boolean {
    val extension = fileName.substringAfterLast('.', "")
    if (extension !in configExtensions) return false
    val stem = fileName.removeSuffix(".$extension")
    if (!stem.startsWith("application")) return false
    val profile = stem.removePrefix("application").trimStart('-', '_', '.')
    return profile.isEmpty() || !isTestProfile(profile)
  }

  /** Recognizes test profile names such as `test`, `integration-test` or `testcontainers`. */
  fun isTestProfile(profile: String): Boolean =
    profile
      .lowercase()
      .split(Regex("[^a-z0-9]+"))
      .filter { it.isNotEmpty() }
      .any { token ->
        token == "test" || token == "tests" || token == "testing" || token.startsWith("test")
      }
}
