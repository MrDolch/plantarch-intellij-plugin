package com.github.mrdolch.plantarchintellijplugin.asm

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.nio.file.Files
import java.util.zip.ZipOutputStream

/**
 * Unit tests for [Asm.toPlantUml] using synthetic class dependencies.
 *
 * Unlike [AsmTest] these tests do not scan real class files: they build
 * [ClassDeps] by hand so every assertion targets one behaviour of the
 * PlantUML emission (filtering, markers, packages, libraries, labels).
 */
class ToPlantUmlTest :
    StringSpec({

      val mainContainer = Container("main")

      fun k(fullname: String, container: Container = mainContainer, art: Klassenart = Klassenart.CLASS) =
          Klasse(container, fullname, art)

      fun id(fullname: String) = fullname.toMd5()

      val allKinds = DepKind.entries.toSet()

      fun params(
          analyze: Set<String>,
          types: Set<DepKind> = allKinds,
          hide: Set<String> = emptySet(),
          markers: MarkerClasses = MarkerClasses(emptySet()),
          libsToHide: Set<String> = emptySet(),
          showLibraries: Boolean = false,
          showPackages: ShowPackages = ShowPackages.FLAT,
          useBy: UseByMethodNames = UseByMethodNames.NONE,
          title: String? = null,
          caption: String? = null,
          inline: String = "",
          compileError: List<String>? = null,
      ) =
          Parameters(
              title = title,
              caption = caption,
              classesToAnalyze = analyze,
              classesToHide = hide,
              markerClasses = markers,
              librariesToHide = libsToHide,
              libraryPaths = emptySet(),
              classPaths = emptySet(),
              showLibraries = showLibraries,
              showPackages = showPackages,
              showUseByMethodNames = useBy,
              targetPumlFile = "",
              plantumlInlineOptions = inline,
              dependencyTypes = types,
              compileError = compileError,
          )

      fun render(
          job: Parameters,
          vararg classDeps: ClassDeps,
          promoted: Set<String> = emptySet(),
          containers: Containers = Containers(),
      ): Result = Asm.toPlantUml(classDeps.toSet(), job, promoted, containers)

      /** Empty jar on disk so Containers registers a real ".jar" container. */
      fun jarSetup(): Pair<Containers, Container> {
        val dir = Files.createTempDirectory("plantarch-lib")
        val jar = dir.resolve("lib.jar")
        ZipOutputStream(jar.toFile().outputStream().buffered()).use { }
        dir.toFile().deleteOnExit()
        jar.toFile().deleteOnExit()
        val containers = Containers()
        containers.addLibrary(jar)
        return containers to Container("lib.jar")
      }

      "renders focus class with inFocus stereotype and implements arrow" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val job = params(analyze = setOf("com.example.A"), types = setOf(DepKind.IMPLEMENTS))

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.IMPLEMENTS, ""))))

        r.plantUml shouldContain "@startuml"
        r.plantUml shouldContain "@enduml"
        r.plantUml shouldContain "set namespaceSeparator ::"
        r.plantUml shouldContain "package \"com.example\" {"
        r.plantUml shouldContain "class \"A\" as ${id("com.example.A")}<<inFocus>><<class>>"
        r.plantUml shouldContain "class \"B\" as ${id("com.example.B")}<<class>>"
        r.plantUml shouldContain "${id("com.example.A")} -up-|> ${id("com.example.B")}"
        r.classesInDiagram shouldBe setOf("com.example.A", "com.example.B")
      }

      "renders extends arrow with dotted line" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val job = params(analyze = setOf("com.example.A"), types = setOf(DepKind.EXTENDS))

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.EXTENDS, ""))))

        r.plantUml shouldContain "${id("com.example.A")} .up.|> ${id("com.example.B")}"
      }

      "filters edges whose kind is not in dependencyTypes" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val job = params(analyze = setOf("com.example.A"), types = setOf(DepKind.IMPLEMENTS))

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.METHOD_CALL, "run"))))

        r.classesInDiagram shouldBe setOf("com.example.A")
        r.plantUml shouldNotContain id("com.example.B")
      }

      "drops self edges" {
        val a = k("com.example.A")
        val job = params(analyze = setOf("com.example.A"))

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, a, DepKind.IMPLEMENTS, ""))))

        r.classesInDiagram shouldBe setOf("com.example.A")
        r.plantUml shouldNotContain "-up-|>"
      }

      "hides classes listed in classesToHide" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val job =
            params(analyze = setOf("com.example.A"), hide = setOf("com.example.B"))

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.IMPLEMENTS, ""))))

        r.classesInDiagram shouldBe setOf("com.example.A")
        r.plantUml shouldNotContain id("com.example.B")
      }

      "excludes marker classes from the diagram and annotates them as stereotypes" {
        val a = k("com.example.A")
        val marker = k("com.example.Marker", art = Klassenart.INTERFACE)
        val job =
            params(
                analyze = setOf("com.example.A"),
                markers = MarkerClasses(setOf("com.example.Marker")),
            )

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, marker, DepKind.IMPLEMENTS, ""))))

        r.classesInDiagram shouldBe setOf("com.example.A")
        r.plantUml shouldContain "class \"A\" as ${id("com.example.A")}<<inFocus>><<Marker>><<class>>"
        // no arrow is emitted towards a marker class, only the stereotype
        r.plantUml shouldNotContain id("com.example.Marker")
      }

      "marker patterns match by prefix and suffix without wildcards" {
        val markers = MarkerClasses(setOf("*Repository", "Svc*"))

        markers.getStereotypes(k("com.example.UserRepository")) shouldBe setOf("Repository")
        markers.getStereotypes(k("com.example.UserService")) shouldBe emptySet()
        markers.contains(k("com.example.Marker")) shouldBe false
        // exact patterns match fullname OR simplename
        MarkerClasses(setOf("Svc")).contains(k("other.Svc")) shouldBe true
      }

      "ShowPackages.NONE uses quoted simple names aliased to md5 ids" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val idA = "com.example.A".toMd5()
        val idB = "com.example.B".toMd5()
        val job =
            params(
                analyze = setOf("com.example.A"),
                types = setOf(DepKind.IMPLEMENTS),
                showPackages = ShowPackages.NONE,
            )

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.IMPLEMENTS, ""))))

        r.plantUml shouldContain "class \"A\" as $idA<<inFocus>><<class>>"
        r.plantUml shouldContain "$idA -up-|> $idB"
        r.plantUml shouldNotContain "set namespaceSeparator ::"
        r.plantUml shouldNotContain "package \""
      }

      "ShowPackages.NESTED uses full package names with md5 ids" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val idA = id("com.example.A")
        val idB = id("com.example.B")
        val job =
            params(
                analyze = setOf("com.example.A"),
                types = setOf(DepKind.IMPLEMENTS),
                showPackages = ShowPackages.NESTED,
            )

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.IMPLEMENTS, ""))))

        r.plantUml shouldContain "!pragma useIntermediatePackages false"
        r.plantUml shouldContain "package \"com.example\" {"
        r.plantUml shouldContain "class \"A\" as $idA<<inFocus>><<class>>"
        r.plantUml shouldContain "$idA -up-|> $idB"
        r.plantUml shouldNotContain "set namespaceSeparator ::"
      }

      "appends title, caption and inline options" {
        val a = k("com.example.A")
        val job =
            params(
                analyze = setOf("com.example.A"),
                title = "My Title",
                caption = "My Caption",
                inline = "skinparam shadowing false",
            )

        val r = render(job, ClassDeps(a, mutableSetOf()))

        r.plantUml shouldContain "title\nMy Title\nendtitle"
        r.plantUml shouldContain "caption\nMy Caption\nendcaption"
        r.plantUml shouldContain "skinparam shadowing false"
      }

      "focus class body lists fields and methods with DEFINITION" {
        val a = k("com.example.A")
        a.fields += "int x"
        a.methods += "void run()"
        val job = params(analyze = setOf("com.example.A"), useBy = UseByMethodNames.DEFINITION)

        val r = render(job, ClassDeps(a, mutableSetOf()))

        r.plantUml shouldContain "    int x\n    ---\n    void run()"
      }

      "focus class body stays empty unless method names are requested" {
        val a = k("com.example.A")
        a.fields += "int x"
        val job = params(analyze = setOf("com.example.A"))

        val r = render(job, ClassDeps(a, mutableSetOf()))

        r.plantUml shouldNotContain "int x"
      }

      "non-focus class body shows accessed members with DEFINITION" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val job = params(analyze = setOf("com.example.A"), useBy = UseByMethodNames.DEFINITION)

        val r =
            render(
                job,
                ClassDeps(
                    a,
                    mutableSetOf(
                        Edge(a, b, DepKind.FIELD_ACCESS, "Counter"),
                        Edge(a, b, DepKind.METHOD_CALL, "run"),
                    ),
                ),
            )

        r.plantUml shouldContain "class \"B\" as ${id("com.example.B")}<<class>> {\n    Counter\n    ---\n    run\n}"
      }

      "non-focus member display gains the UML notation stored on the target class" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        b.fields += "+ COUNTER {static}"
        b.methods += "+ run {abstract}"
        val job = params(analyze = setOf("com.example.A"), useBy = UseByMethodNames.DEFINITION)

        val r =
            render(
                job,
                ClassDeps(
                    a,
                    mutableSetOf(
                        Edge(a, b, DepKind.FIELD_ACCESS, "COUNTER"),
                        Edge(a, b, DepKind.METHOD_CALL, "run"),
                    ),
                ),
            )

        r.plantUml shouldContain
            "class \"B\" as ${id("com.example.B")}<<class>> {\n    + COUNTER {static}\n    ---\n    + run {abstract}\n}"
      }

      "ARROW labels dependency arrows with sorted member names" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val job = params(analyze = setOf("com.example.A"), useBy = UseByMethodNames.ARROW)

        val r =
            render(
                job,
                ClassDeps(
                    a,
                    mutableSetOf(
                        Edge(a, b, DepKind.METHOD_CALL, "run"),
                        Edge(a, b, DepKind.FIELD_ACCESS, "count"),
                    ),
                ),
            )

        r.plantUml shouldContain "${id("com.example.A")} ..> ${id("com.example.B")} : count\\nrun"
      }

      "arrows stay unlabelled unless ARROW is requested" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val job = params(analyze = setOf("com.example.A"), useBy = UseByMethodNames.NONE)

        val r =
            render(
                job,
                ClassDeps(
                    a,
                    mutableSetOf(
                        Edge(a, b, DepKind.METHOD_CALL, "run"),
                        Edge(a, b, DepKind.FIELD_ACCESS, "count"),
                    ),
                ),
            )

        r.plantUml shouldContain "${id("com.example.A")} ..> ${id("com.example.B")}"
        r.plantUml shouldNotContain " : "
      }

      "generic edge is suppressed when an implements edge covers the same pair" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val job =
            params(
                analyze = setOf("com.example.A"),
                types = setOf(DepKind.IMPLEMENTS, DepKind.GENERIC),
            )

        val r =
            render(
                job,
                ClassDeps(
                    a,
                    mutableSetOf(
                        Edge(a, b, DepKind.IMPLEMENTS, ""),
                        Edge(a, b, DepKind.GENERIC, ""),
                    ),
                ),
            )

        r.plantUml.lines().count { it.contains("-up-|>") } shouldBe 1
        r.plantUml shouldNotContain "[dotted]"
      }

      "jar classes only appear when the jar is promoted" {
        val (containers, jarContainer) = jarSetup()
        val a = k("com.example.A")
        val x = Klasse(jarContainer, "com.example.ext.X", Klassenart.CLASS)
        val job = params(analyze = setOf("com.example.A"), types = setOf(DepKind.IMPLEMENTS))

        val withoutPromotion =
            render(job, ClassDeps(a, mutableSetOf(Edge(a, x, DepKind.IMPLEMENTS, ""))), containers = containers)
        withoutPromotion.classesInDiagram shouldBe setOf("com.example.A")

        val withPromotion =
            render(
                job,
                ClassDeps(a, mutableSetOf(Edge(a, x, DepKind.IMPLEMENTS, ""))),
                promoted = setOf("lib.jar"),
                containers = containers,
            )
        withPromotion.classesInDiagram shouldBe setOf("com.example.A", "com.example.ext.X")
        withPromotion.plantUml shouldContain "${id("com.example.A")} -up-|> ${id("com.example.ext.X")}"
      }

      "showLibraries emits jar objects with used classes and dashed arrows" {
        val (containers, jarContainer) = jarSetup()
        val a = k("com.example.A")
        val x = Klasse(jarContainer, "com.example.ext.X", Klassenart.CLASS)
        val job =
            params(
                analyze = setOf("com.example.A"),
                types = setOf(DepKind.FIELD_TYPE),
                showLibraries = true,
            )

        val r =
            render(job, ClassDeps(a, mutableSetOf(Edge(a, x, DepKind.FIELD_TYPE, "dep"))), containers = containers)

        r.plantUml shouldContain "object \"lib.jar\" as ${jarContainer.id} {"
        r.plantUml shouldContain "com.example.ext.X"
        r.plantUml shouldContain "${id("com.example.A")} ..> ${jarContainer.id}"
        r.libraryPaths shouldBe setOf("lib.jar")
        r.containersInDiagram shouldBe setOf("lib.jar")
      }

      "librariesToHide suppresses jar objects and arrows" {
        val (containers, jarContainer) = jarSetup()
        val a = k("com.example.A")
        val x = Klasse(jarContainer, "com.example.ext.X", Klassenart.CLASS)
        val job =
            params(
                analyze = setOf("com.example.A"),
                types = setOf(DepKind.FIELD_TYPE),
                showLibraries = true,
                libsToHide = setOf("lib.jar"),
            )

        val r =
            render(job, ClassDeps(a, mutableSetOf(Edge(a, x, DepKind.FIELD_TYPE, "dep"))), containers = containers)

        r.plantUml shouldNotContain "object \"lib.jar\""
        r.libraryPaths shouldBe emptySet()
      }

      "annotation arrows point upwards" {
        val a = k("com.example.A")
        val annotation = k("com.example.NeedsAuth", art = Klassenart.ANNOTATION)
        val job = params(analyze = setOf("com.example.A"), types = setOf(DepKind.ANNOTATION))

        val r = render(job, ClassDeps(a, mutableSetOf(Edge(a, annotation, DepKind.ANNOTATION, ""))))

        // annotation arrows get the "up" direction; with no member names the arrow is dotted
        r.plantUml shouldContain "${id("com.example.A")} .[dotted]up.> ${id("com.example.NeedsAuth")}"
      }

      "compile error renders an error note between title and caption instead of classes" {
        val a = k("com.example.A")
        val job =
            params(
                analyze = setOf("com.example.A"),
                title = "My Title",
                caption = "My Caption",
                compileError = listOf("cannot find symbol: class Foo"),
            )

        val r = render(job, ClassDeps(a, mutableSetOf()))

        r.plantUml shouldContain "note as PLANTARCH_BUILD_ERROR"
        r.plantUml shouldContain "<b>Build failed</b>"
        r.plantUml shouldContain "cannot find symbol: class Foo"
        r.plantUml shouldContain "title\nMy Title\nendtitle"
        r.plantUml shouldContain "caption\nMy Caption\nendcaption"
        // no classes or edges are emitted when the build failed
        r.plantUml shouldNotContain id("com.example.A")
        r.classesInDiagram shouldBe emptySet()
        r.deps shouldBe emptySet()
      }

      "compile error without messages still shows the failure note" {
        val job = params(analyze = emptySet(), compileError = emptyList())

        val r = render(job)

        r.plantUml shouldContain "note as PLANTARCH_BUILD_ERROR"
        r.plantUml shouldContain "<b>Build failed</b>"
        r.plantUml shouldNotContain "----"
      }

      "renderDiagram short-circuits to the error diagram on compile failure" {
        val job = params(analyze = setOf("com.example.A"), compileError = listOf("boom"))

        val r = Asm.renderDiagram(job)

        r.plantUml shouldContain "note as PLANTARCH_BUILD_ERROR"
        r.plantUml shouldContain "boom"
        r.classesInDiagram shouldBe emptySet()
      }
    })