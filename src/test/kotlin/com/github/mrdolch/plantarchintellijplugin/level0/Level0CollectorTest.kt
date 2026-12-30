package com.github.mrdolch.plantarchintellijplugin.level0

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.nio.file.Files
import java.nio.file.Path
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

class Level0CollectorTest :
    StringSpec({
      fun tempDir(): Path = Files.createTempDirectory("level0-test")

      fun writeClass(dir: Path, internalName: String, build: (ClassWriter) -> Unit): Path {
        val writer = ClassWriter(0)
        build(writer)
        val bytes = writer.toByteArray()
        val target = dir.resolve("$internalName.class")
        Files.createDirectories(target.parent)
        Files.write(target, bytes)
        return target
      }

      fun sampleClass(
          internalName: String,
          access: Int = Opcodes.ACC_PUBLIC,
          interfaces: Array<String> = emptyArray(),
          annotations: List<String> = emptyList(),
          strings: List<String> = emptyList(),
          calls: List<String> = emptyList(),
          superName: String = "java/lang/Object",
      ): (ClassWriter) -> Unit = { writer ->
        writer.visit(Opcodes.V17, access, internalName, null, superName, interfaces)
        annotations.forEach { desc ->
          writer
              .visitAnnotation(desc, true)
              ?.visitEnd()
        }
        val method = writer.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null)
        method.visitCode()
        strings.forEach { method.visitLdcInsn(it) }
        calls.forEach { owner ->
          method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "call", "()V", false)
        }
        method.visitInsn(Opcodes.RETURN)
        method.visitMaxs(1, 1)
        method.visitEnd()
        writer.visitEnd()
      }

      "GradleCollector parses dependencies and updates cache" {
        val dir = tempDir()
        Files.writeString(
            dir.resolve("build.gradle.kts"),
            """
            dependencies {
              implementation("org.ow2.asm:asm:9.10.1")
              api("com.example:core:1.2.3")
              testImplementation("org.junit.jupiter:junit-jupiter:5.0.0")
            }
            """
                .trimIndent(),
        )
        val context = Level0ProjectContext("Demo", dir)
        val collector = GradleCollector()

        collector.isApplicable(context) shouldBe true
        val model = collector.collect(context, AnalysisCache())

        model.elements.map { it.id } shouldContainAll listOf("org.ow2.asm:asm", "com.example:core")
        model.elements.map { it.id } shouldNotContain "org.junit.jupiter:junit-jupiter"
        model.elements.first { it.id == "org.ow2.asm:asm" }.type shouldBe ElementType.LIBRARY
        model.cache.libraries["org.ow2.asm:asm"]?.version shouldBe "9.10.1"
        model.relationships
            .map { Triple(it.from, it.to, it.type) }
            .shouldContain(Triple(SYSTEM_ELEMENT_ID, "org.ow2.asm:asm", RelationshipType.USES))
      }

      "MavenCollector parses pom.xml and skips test scope" {
        val dir = tempDir()
        Files.writeString(
            dir.resolve("pom.xml"),
            """
            <project>
              <dependencies>
                <dependency>
                  <groupId>org.slf4j</groupId>
                  <artifactId>slf4j-api</artifactId>
                  <version>2.0.16</version>
                </dependency>
                <dependency>
                  <groupId>junit</groupId>
                  <artifactId>junit</artifactId>
                  <version>4.13.2</version>
                  <scope>test</scope>
                </dependency>
              </dependencies>
            </project>
            """
                .trimIndent(),
        )
        val context = Level0ProjectContext("Demo", dir)
        val collector = MavenCollector()

        collector.isApplicable(context) shouldBe true
        val model = collector.collect(context, AnalysisCache())

        model.elements.map { it.id } shouldContain "org.slf4j:slf4j-api"
        model.elements.map { it.id } shouldNotContain "junit:junit"
        model.cache.libraries["org.slf4j:slf4j-api"]?.group shouldBe "org.slf4j"
      }

      "DatabaseCollector parses properties and yaml datasource urls" {
        val dir = tempDir()
        val resources = dir.resolve("src/main/resources")
        Files.createDirectories(resources)
        Files.writeString(
            resources.resolve("application.properties"),
            "spring.datasource.url=jdbc:postgresql://db.example:5432/app\n",
        )
        val context =
            Level0ProjectContext(
                name = "Demo",
                baseDir = dir,
                classpath = listOf(Path.of("postgresql-42.7.jar")),
            )
        val collector = DatabaseCollector()

        collector.isApplicable(context) shouldBe true
        val model = collector.collect(context, AnalysisCache())

        val element = model.elements.single { it.id == "db:jdbc:postgresql://db.example:5432/app" }
        element.name shouldBe "db.example:5432"
        element.type shouldBe ElementType.SYSTEM
        element.direction shouldBe Direction.INCOMING
        element.metadata["protocol"] shouldBe "JDBC"
      }

      "RestApiCollector detects URLs from classes calling HTTP clients" {
        val dir = tempDir()
        val classDir = dir.resolve("classes")
        writeClass(
                classDir,
                "com/example/ApiClient",
                sampleClass(
                    "com/example/ApiClient",
                    strings = listOf("https://api.example.com/v1/orders"),
                    calls = listOf("okhttp3/OkHttpClient"),
                ),
            )
            .let { }
        val context =
            Level0ProjectContext(
                name = "Demo",
                baseDir = dir,
                classpath = listOf(Path.of("okhttp-4.12.0.jar")),
                classDirs = listOf(classDir),
            )
        val collector = RestApiCollector()

        collector.isApplicable(context) shouldBe true
        val model = collector.collect(context, AnalysisCache())

        val element = model.elements.single { it.id == "rest:https://api.example.com/v1/orders" }
        element.name shouldBe "api.example.com"
        element.metadata["protocol"] shouldBe "HTTP"
        model.cache.classes.keys shouldContain "com.example.ApiClient"
      }

      "ClassAnalysisCollector caches classes and analyzes interfaces" {
        val dir = tempDir()
        val classDir = dir.resolve("classes")
        writeClass(
            classDir,
            "com/example/Service",
            sampleClass(
                "com/example/Service",
                access = Opcodes.ACC_PUBLIC or Opcodes.ACC_INTERFACE or Opcodes.ACC_ABSTRACT,
                annotations = listOf("Lorg/example/Service;"),
            ),
        )
        val context =
            Level0ProjectContext(name = "Demo", baseDir = dir, classDirs = listOf(classDir))
        val collector = ClassAnalysisCollector()

        collector.isApplicable(context) shouldBe true
        val model = collector.collect(context, AnalysisCache())

        model.elements.single().id shouldBe "com.example.Service"
        model.elements.single().type shouldBe ElementType.INTERFACE
        val info = model.cache.classes.getValue("com.example.Service")
        info.isInterface shouldBe true
        info.annotations shouldContain "org.example.Service"
        model.cache.containers.getValue("com.example").type shouldBe ContainerType.PACKAGE

        // A second run reuses the cached ClassInfo instead of replacing it.
        val cached =
            AnalysisCache(
                classes =
                    mapOf(
                        "com.example.Service" to
                            ClassInfo(
                                name = "com.example.Service",
                                packageName = "com.example",
                                isInterface = false,
                                superClass = null,
                                interfaces = emptyList(),
                            )
                    )
            )
        val second = collector.collect(context, cached)
        second.cache.classes.getValue("com.example.Service").isInterface shouldBe false
      }

      "ServiceCollector detects annotated service classes as offered services" {
        val dir = tempDir()
        val classDir = dir.resolve("classes")
        writeClass(
            classDir,
            "com/example/DemoService",
            sampleClass(
                "com/example/DemoService",
                annotations = listOf("Lcom/example/Service;"),
            ),
        )
        val context =
            Level0ProjectContext(name = "Demo", baseDir = dir, classDirs = listOf(classDir))
        val collector = ServiceCollector()

        collector.isApplicable(context) shouldBe true
        val model = collector.collect(context, AnalysisCache())

        val element = model.elements.single()
        element.id shouldBe "service:com.example.DemoService"
        element.name shouldBe "DemoService"
        element.type shouldBe ElementType.INTERFACE
        element.direction shouldBe Direction.OUTGOING
        model.relationships.single().type shouldBe RelationshipType.PROVIDES
        model.cache.classes.keys shouldContain "com.example.DemoService"
      }

      "Registry supports register, unregister and applicability filtering" {
        val dir = tempDir()
        Files.writeString(dir.resolve("build.gradle.kts"), "")
        val context = Level0ProjectContext("Demo", dir)
        val registry = Level0CollectorRegistry()
        registry.register(GradleCollector())
        registry.register(DatabaseCollector())

        registry.getCollectors().map { it.id } shouldContainAll listOf("gradle", "database")
        registry.getApplicableCollectors(context).map { it.id } shouldBe listOf("gradle")

        registry.unregister("gradle")
        registry.getCollectors().map { it.id } shouldBe listOf("database")
      }

      "Level0DiagramGenerator merges collectors and renders PlantUML" {
        val dir = tempDir()
        Files.writeString(
            dir.resolve("build.gradle.kts"),
            """dependencies { implementation("org.ow2.asm:asm:9.10.1") }""",
        )
        val resources = dir.resolve("src/main/resources")
        Files.createDirectories(resources)
        Files.writeString(
            resources.resolve("application.properties"),
            "spring.datasource.url=jdbc:postgresql://db.example:5432/app\n",
        )
        val context =
            Level0ProjectContext(
                name = "Demo",
                baseDir = dir,
                classpath = listOf(Path.of("postgresql-42.7.jar")),
            )

        val generator = Level0DiagramGenerator()
        val model = generator.generateModel(context)
        val plantuml = generator.generate(context)

        model.elements.map { it.id } shouldContainAll
            listOf("org.ow2.asm:asm", "db:jdbc:postgresql://db.example:5432/app")
        plantuml shouldContain "@startuml"
        plantuml shouldContain "component \"Demo\\n(System under Development)\" as sud"
        plantuml shouldContain "component \"asm\" as el_"
        plantuml shouldContain "database \"db.example:5432\" as el_"
        plantuml shouldContain "sud --> el_"
        plantuml shouldContain "@enduml"
        plantuml shouldNotContain "rest-api"
      }

      "Level0Configuration can disable collectors and exclude elements" {
        val dir = tempDir()
        Files.writeString(
            dir.resolve("build.gradle.kts"),
            """
            dependencies {
              implementation("org.ow2.asm:asm:9.10.1")
              implementation("com.example:core:1.0.0")
            }
            """
                .trimIndent(),
        )
        val resources = dir.resolve("src/main/resources")
        Files.createDirectories(resources)
        Files.writeString(
            resources.resolve("application.properties"),
            "spring.datasource.url=jdbc:postgresql://db.example:5432/app\n",
        )
        Files.writeString(
            dir.resolve("plantarch-level0.yml"),
            """
            level0:
              collectors:
                database:
                  enabled: false
                gradle:
                  enabled: true
                  exclude:
                    - "org.ow2.asm"
            """
                .trimIndent(),
        )
        val context =
            Level0ProjectContext(
                name = "Demo",
                baseDir = dir,
                classpath = listOf(Path.of("postgresql-42.7.jar")),
            )
        val config = Level0Configuration.load(dir)

        config.isEnabled("database") shouldBe false
        config.isEnabled("gradle") shouldBe true
        config.isEnabled("maven") shouldBe true
        config.excludes("gradle") shouldBe listOf("org.ow2.asm")

        val model = Level0DiagramGenerator().generateModel(context)
        model.elements.map { it.id } shouldBe listOf("com.example:core")
      }
    })
