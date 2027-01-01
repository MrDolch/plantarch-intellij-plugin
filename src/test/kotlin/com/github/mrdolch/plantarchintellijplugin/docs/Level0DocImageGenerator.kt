package com.github.mrdolch.plantarchintellijplugin.docs

import com.github.mrdolch.plantarchintellijplugin.level0.Level0DiagramGenerator
import com.github.mrdolch.plantarchintellijplugin.level0.Level0ProjectContext
import com.github.mrdolch.plantarchintellijplugin.level0.Level0RenderOptions
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Path
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader

/**
 * Renders the plugin's own Level-0 system-context diagram as a documentation image: it analyses the
 * compiled plugin classes and their dependencies with the real Level-0 collector pipeline and
 * writes the PlantUML source plus an SVG into the output directory. The SVG uses PlantUML's
 * deterministic width table so font metrics of the build machine cannot churn the committed image
 * (same rationale as [DocsImagesGenerator]).
 *
 * It mirrors the IDE output the plugin produces for the "system under development" (this plugin
 * itself), so the diagram can be embedded into the architecture docs (docs/arc42.adoc). Invoked by
 * the Gradle task `level0DocImages`; the dependency jars for the analysis are passed via a file
 * with one jar path per line (written by the task).
 *
 * Usage: Level0DocImageGenerator [outputDir] [classDir] [baseDir] [librariesFile]
 */
object Level0DocImageGenerator {

  private const val PROJECT_NAME = "plantarch-intellij-plugin"
  private const val FILE_BASE = "level-0-system-context"

  @JvmStatic
  fun main(args: Array<String>) {
    val outDir = File(args.getOrNull(0) ?: "docs/images")
    val classDir = Path.of(args.getOrNull(1) ?: "build/classes/kotlin/main")
    val baseDir = Path.of(args.getOrNull(2) ?: ".")
    require(classDir.toFile().isDirectory) { "Klassenverzeichnis nicht gefunden: $classDir" }
    outDir.mkdirs()

    val classpath =
      args
        .getOrNull(3)
        ?.let { File(it).readLines() }
        ?.map { Path.of(it.trim()) }
        ?.filter { it.toFile().exists() } ?: emptyList()

    val context =
      Level0ProjectContext(
        name = PROJECT_NAME,
        baseDir = baseDir,
        classpath = classpath,
        classDirs = listOf(classDir),
      )

    val options =
      Level0RenderOptions(
        title = "Level-0: $PROJECT_NAME",
        caption = "System boundary and external systems",
        plantumlInlineOptions = "skinparam linetype polyline",
      )

    val puml = Level0DiagramGenerator().generate(context, options)
    File(outDir, "$FILE_BASE.puml").writeText(puml)
    val svg = renderSvg(puml)
    File(outDir, "$FILE_BASE.svg").writeText(svg)
    println(
      "level0-doc: $FILE_BASE.puml/.svg — ${classpath.size} Libraries, ${svg.length} Byte SVG",
    )
  }

  private fun renderSvg(plantUml: String): String {
    val reader = SourceStringReader(plantUml)
    val out = ByteArrayOutputStream()
    reader.generateImage(out, FileFormatOption(FileFormat.SVG_DETERMINISTIC))
    require(out.size() > 0) { "PlantUML lieferte kein SVG" }
    return out.toString(Charsets.UTF_8)
  }
}
