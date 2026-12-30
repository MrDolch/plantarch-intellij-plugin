package com.github.mrdolch.plantarchintellijplugin.asm

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Handle
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import java.nio.file.Files
import java.nio.file.Path

/**
 * Lädt die kompilierten Fixtures von Disk und prüft, was der Collector
 * extrahiert: Member-Notation (UML-Marker/-Annotationen) und die
 * Abhängigkeits-Kanten zwischen den Fixture-Klassen.
 */
class ClassDependencyCollectorTest :
    StringSpec({

      val fixturePackage =
          Path.of("build/classes/kotlin/test/com/github/mrdolch/plantarchintellijplugin/asm")

      fun scan(containers: Containers = Containers()): Set<ClassDeps> =
          Asm.scanClassPath(containers, setOf(fixturePackage))

      "collects members with their UML notation" {
        val fixture =
            scan()
                .first { it.owner.fullname == MemberFixture::class.java.canonicalName }
                .owner

        // const val in a companion object compiles to a public static final field;
        // UML notation: + visibility, {static} annotation (final has no UML form)
        fixture.fields shouldContain "+ VERSION {static}"
        fixture.methods shouldContain "+ doWork {abstract}"
        // private members are collected now, too (previously only public ones)
        fixture.methods shouldContain "- helper"
        // constructors are displayed as the class name, never as <init>
        fixture.methods shouldNotContain "<init>"
      }

      "collects the uses dependency when a class calls a method of another class" {
        val source = scan().first { it.owner.fullname == CallSource::class.java.canonicalName }

        val calls =
            source.deps
                .filter { it.kind == DepKind.METHOD_CALL }
                .map { "${it.to.simplename}.${it.name}" }

        // Kotlin fügt synthetische Kanten hinzu (impliziter Object.<init>-super()-Aufruf
        // und Intrinsics.checkNotNullParameter für Nicht-Null-Parameter) — auf die
        // eigentliche Abhängigkeit grenzen
        calls.filter { it.startsWith("CallTarget.") } shouldBe listOf("CallTarget.ping")
      }

      "renders the method call as an arrow from source to target" {
        val containers = Containers()
        // Root statt Package-Ordner übergeben: addLibrary relativiert die Pfade
        // gegen das übergebene Verzeichnis, sonst fehlen die Package-Namen in den
        // registrierten Fullnames und die Klasse landet in Containers.UNKNOWN
        containers.addLibrary(Path.of("build/classes/kotlin/test"))
        val job =
            Parameters(
                title = null,
                caption = null,
                classesToAnalyze = setOf(CallSource::class.java.canonicalName),
                libraryPaths = emptySet(),
                classPaths = setOf(fixturePackage),
                targetPumlFile = "",
                plantumlInlineOptions = "",
                showPackages = ShowPackages.FLAT,
                showUseByMethodNames = UseByMethodNames.ARROW,
                dependencyTypes = setOf(DepKind.METHOD_CALL),
            )

        val result = Asm.toPlantUml(scan(containers), job, emptySet(), containers)

        val sourceId = CallSource::class.java.canonicalName.toMd5()
        val targetId = CallTarget::class.java.canonicalName.toMd5()
        result.plantUml shouldContain "$sourceId ..> $targetId : ping"
      }

      "recognizes a javac-style method reference as a call to the referenced method" {
        // javac verdrahtet `list.forEach(CallTarget::ping)` als InvokeDynamic, deren
        // Bootstrap-Argumente einen Handle direkt auf CallTarget.ping enthalten (ohne
        // synthetische Body-Methode). Das Bytecode-Muster wird mit ASM gebaut statt
        // mit einer Java-Fixture: das checkstyle-Plugin hat keine Config und würde
        // auf jeder Java-Quelle scheitern — ASM ist deterministisch und
        // compilerunabhängig.
        val cw = ClassWriter(0)
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "synthetic/IndyRefSource", null, "java/lang/Object", null)
        val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "viaRef", "(Ljava/util/List;)V", null, null)
        mv.visitCode()
        mv.visitInvokeDynamicInsn(
            "accept",
            "()Ljava/util/function/Consumer;",
            Handle(
                Opcodes.H_INVOKESTATIC,
                "java/lang/invoke/LambdaMetafactory",
                "metafactory",
                "(Ljava/lang/invoke/MethodHandles\$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
                false,
            ),
            Type.getObjectType("java/util/function/Consumer"),
            Handle(
                Opcodes.H_INVOKEVIRTUAL,
                "synthetic/CallTarget",
                "ping",
                "()Ljava/lang/String;",
                false,
            ),
            Handle(
                Opcodes.H_INVOKEINTERFACE,
                "java/util/function/Consumer",
                "accept",
                "(Ljava/lang/Object;)V",
                true,
            ),
        )
        mv.visitInsn(Opcodes.POP)
        mv.visitInsn(Opcodes.RETURN)
        mv.visitMaxs(1, 2)
        mv.visitEnd()
        cw.visitEnd()

        val edges = mutableSetOf<Edge>()
        ClassReader(cw.toByteArray())
            .accept(
                ClassDependencyCollector(Containers(), edges),
                ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES,
            )

        val calls =
            edges.filter { it.kind == DepKind.METHOD_CALL }.map { "${it.to.simplename}.${it.name}" }

        // Der direkte Handle behält seinen eigenen Namen — nicht den SAM-Namen
        // "accept"; der instanziierte SAM-Handle (Consumer.accept) und die BSM
        // sind keine Abhängigkeiten
        calls shouldBe listOf("CallTarget.ping")
      }

      "recognizes a Kotlin method reference as a call to the referenced method" {
        val source = scan().first { it.owner.fullname == CallSourceRef::class.java.canonicalName }

        val calls =
            source.deps
                .filter { it.kind == DepKind.METHOD_CALL }
                .map { "${it.to.simplename}.${it.name}" }

        // Kotlin bildet die Ref über eine $sam$-Adapter-Klasse ab; dank der
        // $-Truncation landet die Kante bei CallSourceRef — mit Namen "ping"
        // (nicht "accept")
        calls shouldContain "CallTarget.ping"
        calls.filter { it.endsWith(".accept") } shouldBe emptyList()
      }

      "recognizes the call inside a SAM lambda, not the SAM method name" {
        val source = scan().first { it.owner.fullname == CallSource::class.java.canonicalName }

        val calls =
            source.deps
                .filter { it.kind == DepKind.METHOD_CALL }
                .map { "${it.to.simplename}.${it.name}" }

        // Der Lambda-Body ist eine synthetische Methode von CallSource — ihr Aufruf
        // wird gesammelt (Trigger/Direktaufruf deduplizieren auf dieselbe Kante)
        calls.filter { it.startsWith("CallTarget.") } shouldBe listOf("CallTarget.ping")
        // Die Indy-Maschinerie (LambdaMetafactory, Consumer.accept) ist keine Abhängigkeit
        calls.filter { it.endsWith(".accept") } shouldBe emptyList()
      }

      "emits an entry for a class without outgoing dependencies" {
        // Eine leere Klasse (z.B. das Marker-Interface DemoMarker aus dem
        // Demo-Projekt) hat keine Superklasse, Felder oder Methoden: null
        // Kanten. Sie wurde besucht und muss im Scan-Ergebnis stehen —
        // sonst ist ein Fokus auf sie ein leeres Diagramm.
        val dir = Files.createTempDirectory("plantarch-edgeless")
        val cw = ClassWriter(0)
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "Edgeless", null, "java/lang/Object", null)
        cw.visitEnd()
        val classFile = dir.resolve("Edgeless.class").toFile()
        classFile.writeBytes(cw.toByteArray())
        classFile.deleteOnExit()
        dir.toFile().deleteOnExit()
        val containers = Containers()
        containers.addLibrary(dir)

        val deps = Asm.scanClassPath(containers, setOf(dir))

        deps.map { it.owner.fullname } shouldContain "Edgeless"
        deps.single { it.owner.fullname == "Edgeless" }.deps shouldBe emptySet()
      }
    })