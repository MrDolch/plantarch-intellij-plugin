package com.github.mrdolch.plantarchintellijplugin.level0

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.module.Module
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.modules
import com.intellij.openapi.roots.CompilerModuleExtension
import com.intellij.openapi.roots.ModuleRootManager
import com.intellij.openapi.vfs.toNioPathOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.absolutePathString
import kotlin.io.path.name

/**
 * IntelliJ-independent view of the project data needed by Level-0 collectors.
 *
 * Keeping this separate from [Project] makes collectors testable with plain temporary directories
 * and synthetic class files.
 */
data class Level0ProjectContext(
  val name: String,
  val baseDir: Path,
  /** Library / dependency roots (JARs, class directories). */
  val classpath: List<Path> = emptyList(),
  /** Compiler output directories containing the project's own classes. */
  val classDirs: List<Path> = emptyList(),
) {
  /** All compiled class files of this project (not libraries). */
  fun classFiles(): List<Path> =
    classDirs
      .filter { Files.isDirectory(it) }
      .distinct()
      .flatMap { dir ->
        Files.walk(dir).use { stream ->
          stream
            .filter { Files.isRegularFile(it) && it.toString().endsWith(".class") }
            .filter { it.name != "module-info.class" }
            .filter { !it.isTestClassFile() }
            .sorted()
            .toList()
        }
      }

  fun classpathNames(): List<String> = classpath.map { it.name }
}

private val testClassOutputMarkers =
  listOf(
    "/classes/java/test/",
    "/classes/java/testFixtures/",
    "/classes/kotlin/test/",
    "/classes/kotlin/testFixtures/",
    "/classes/scala/test/",
    "/target/test-classes/",
    "/out/test/",
    "/out/testClasses/",
    "/src/test/",
  )

private fun Path.isTestClassFile(): Boolean {
  val normalized = toString().replace('\\', '/')
  return testClassOutputMarkers.any { marker -> normalized.contains(marker) }
}

/** Builds the collector-facing project view from an IntelliJ [Project]. */
fun Project.toLevel0Context(): Level0ProjectContext =
  ReadAction.compute<Level0ProjectContext, RuntimeException> {
    val modules = modules
    val baseDir = basePath?.let { Path.of(it) } ?: Path.of("")
    Level0ProjectContext(
      name = name,
      baseDir = baseDir,
      classpath = modules.flatMap { it.level0Classpath() }.distinct(),
      classDirs = modules.flatMap { it.level0ClassDirs() }.distinct(),
    )
  }

private fun Module.level0ClassDirs(): List<Path> =
  listOfNotNull(
    CompilerModuleExtension.getInstance(this)?.compilerOutputPath?.toNioPathOrNull(),
  )

private fun Module.level0Classpath(): List<Path> =
  ModuleRootManager.getInstance(this)
    .orderEntries()
    .productionOnly()
    .classes()
    .roots
    .map { File(it.path).toPath() }
    .map { Path.of(it.absolutePathString().removeSuffix("!")) }
