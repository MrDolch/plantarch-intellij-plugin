package com.github.mrdolch.plantarchintellijplugin.docs

import com.github.mrdolch.plantarchintellijplugin.asm.Asm
import com.github.mrdolch.plantarchintellijplugin.asm.DepKind
import com.github.mrdolch.plantarchintellijplugin.asm.MarkerClasses
import com.github.mrdolch.plantarchintellijplugin.asm.Parameters
import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import com.github.mrdolch.plantarchintellijplugin.configuration.Configuration
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Path
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader

/**
 * Renders the plugin's own dependency diagrams as documentation images: it
 * analyses the compiled plugin classes with the real [Asm.renderDiagram]
 * pipeline and writes one SVG and the plain PlantUML source (without the
 * plugin state block) per image into the output directory. The SVG is rendered
 * with PlantUML's deterministic width table so font metrics of the build
 * machine cannot churn the committed images; PNG output is omitted for the
 * same reason (rasterized text depends on machine fonts).
 *
 * It renders two feature demos for the docs: external libraries plus method
 * names on the arrows (ARROW), and the member list of a focused class with a
 * moderate member count (FOCUSED_ONLY). Invoked by the Gradle task
 * `docsImages`, which is wired into `build`; the library jars for the
 * libraries image are passed via a file with one jar path per line (written
 * by the task).
 *
 * Usage: DocsImagesGenerator [outputDir] [classDir] [librariesFile]
 */
object DocsImagesGenerator {

  private const val ACTION_START =
      "com.github.mrdolch.plantarchintellijplugin.app.ActionStartNewDiagram"
  private const val STATE_HISTORY =
      "com.github.mrdolch.plantarchintellijplugin.diagram.view.StateHistory"

  /** Ein zu renderndes Bild: Focus, Dateiname, Anzeigemodus und Feature-Optionen. */
  private data class DocImage(
      val focus: String,
      val fileBase: String,
      val mode: ShowPackages,
      val methodNames: UseByMethodNames,
      val libraries: Boolean,
  )

  private val IMAGES =
      listOf(
          // Feature-Demos für die Doku: externe Libraries + Methodennamen an
          // den Kanten (ARROW) — klein gehalten mit ActionStartNewDiagram als
          // Focus — sowie die Member-Liste einer Klasse mit moderatem
          // Member-Umfang (FOCUSED_ONLY, Focus StateHistory).
          DocImage(
              ACTION_START,
              "action-start-new-diagram-libraries",
              ShowPackages.NONE,
              UseByMethodNames.ARROW,
              true,
          ),
          DocImage(
              STATE_HISTORY,
              "state-history-members",
              ShowPackages.NONE,
              UseByMethodNames.FOCUSED_ONLY,
              false,
          ),
      )

  @JvmStatic
  fun main(args: Array<String>) {
    val outDir = File(args.getOrNull(0) ?: "docs/images")
    val classDir = Path.of(args.getOrNull(1) ?: "build/classes/kotlin/main")
    require(classDir.toFile().isDirectory) { "Klassenverzeichnis nicht gefunden: $classDir" }
    outDir.mkdirs()

    val libraryPaths =
        args.getOrNull(2)
            ?.let { File(it).readLines() }
            ?.map { Path.of(it.trim()) }
            ?.filter { it.toFile().exists() }
            ?.toSet()
            ?: emptySet()

    // Die Plugin-Defaults (Styles, Marker) verwenden, damit die Bilder exakt
    // dem Output zeigen, den das Plugin in der IDE erzeugt.
    val configuration = Configuration()
    val markers =
        MarkerClasses(
            configuration.markerClasses.split("\n").map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet())

    for (image in IMAGES) {
      val useLibraries = image.libraries && libraryPaths.isNotEmpty()
      val parameters =
          Parameters(
              title = "Details of ${image.focus.substringAfterLast('.')}",
              caption = "Dependencies of\n${image.focus}",
              classesToAnalyze = setOf(image.focus),
              markerClasses = markers,
              librariesToHide = setOf("jrt.jar"),
              libraryPaths = if (useLibraries) libraryPaths else emptySet(),
              classPaths = setOf(classDir),
              showLibraries = useLibraries,
              showPackages = image.mode,
              showUseByMethodNames = image.methodNames,
              targetPumlFile = "",
              plantumlInlineOptions = configuration.plantumlOptions,
              dependencyTypes = DepKind.values().toSet(),
          )
      val result = Asm.renderDiagram(parameters)
      require(image.focus in result.classesInDiagram) {
          "Focus-Klasse ${image.focus} wurde nicht analysiert (build/classes aktuell?)"
      }
      require(!image.libraries || useLibraries) {
          "Libraries-Bild '${image.fileBase}' braucht die libraries-Datei (args[2])"
      }

      val svg = renderSvg(result.plantUml)
      File(outDir, "${image.fileBase}.svg").writeText(svg)
      // Die reine Diagramm-Quelle ohne Plugin-State-Block (@startOption-
      // PanelState …), damit die .puml für sich allein rendert.
      File(outDir, "${image.fileBase}.puml").writeText(result.plantUml)
      println(
          "docs-images: ${image.fileBase}.svg/.puml — ${result.classesInDiagram.size} Klassen, " +
              "${result.containersInDiagram.size} Container, ${svg.length} Byte SVG")
    }
  }

  /**
   * Wie die Plugin-Anzeige (SourceStringReader, vgl. PngViewerPanel), aber mit
   * [FileFormat.SVG_DETERMINISTIC]: PlantUML nutzt dann eine eingebaute
   * Zeichenbreitentabelle statt der AWT-/Systemschrift-Metriken, damit die
   * committeten SVGs unabhängig von den installierten Fonts der Build-Umgebung
   * identisch bleiben (die Plugin-Anzeige selbst bleibt bei [FileFormat.SVG]).
   */
  private fun renderSvg(plantUml: String): String {
    val reader = SourceStringReader(plantUml)
    val out = ByteArrayOutputStream()
    reader.generateImage(out, FileFormatOption(FileFormat.SVG_DETERMINISTIC))
    require(out.size() > 0) { "PlantUML lieferte kein SVG" }
    return out.toString(Charsets.UTF_8)
  }
}