package com.github.mrdolch.plantarchintellijplugin.level0

import com.github.mrdolch.plantarchintellijplugin.level0.collector.ClassAnalysisCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.DatabaseCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.GradleCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.MainMethodCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.MavenCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.MessageQueueCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.PluginExtensionsCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.RestApiCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.ServiceCollector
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
  StringSpec(
    {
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
          writer.visitAnnotation(desc, true)?.visitEnd()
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

      fun sampleMainClass(
        internalName: String,
        mainAccess: Int = Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC,
        descriptor: String = "([Ljava/lang/String;)V",
      ): (ClassWriter) -> Unit = { writer ->
        writer.visit(
          Opcodes.V17,
          Opcodes.ACC_PUBLIC,
          internalName,
          null,
          "java/lang/Object",
          emptyArray(),
        )
        val method = writer.visitMethod(mainAccess, "main", descriptor, null, null)
        method.visitCode()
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
            testRuntimeOnly("junit:junit:4.13.2")
            testCompileOnly("org.mockito:mockito-core:5.0.0")
            testAnnotationProcessor("com.example:test-processor:1.0.0")
            testCompile("com.example:old-test:1.0.0")
            testRuntime("com.example:old-test-runtime:1.0.0")
            kaptTest("com.example:test-kapt:1.0.0")
            testFixturesImplementation("com.example:test-fixtures:1.0.0")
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
        model.elements.map { it.id } shouldNotContain "junit:junit"
        model.elements.map { it.id } shouldNotContain "org.mockito:mockito-core"
        model.elements.map { it.id } shouldNotContain "com.example:test-processor"
        model.elements.map { it.id } shouldNotContain "com.example:old-test"
        model.elements.map { it.id } shouldNotContain "com.example:old-test-runtime"
        model.elements.map { it.id } shouldNotContain "com.example:test-kapt"
        model.elements.map { it.id } shouldNotContain "com.example:test-fixtures"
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
              <dependency>
                <groupId>org.mockito</groupId>
                <artifactId>mockito-core</artifactId>
                <version>5.0.0</version>
                <scope> TEST </scope>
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
        model.elements.map { it.id } shouldNotContain "org.mockito:mockito-core"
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
          .let {}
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
                  ),
              ),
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

      "MainMethodCollector detects public static main methods as entry points" {
        val dir = tempDir()
        val classDir = dir.resolve("classes")
        writeClass(classDir, "com/example/DemoApp", sampleMainClass("com/example/DemoApp"))
        // Classes without a main method must not produce entry-point elements.
        writeClass(classDir, "com/example/Helper", sampleClass("com/example/Helper"))
        val context =
          Level0ProjectContext(name = "Demo", baseDir = dir, classDirs = listOf(classDir))
        val collector = MainMethodCollector()

        collector.isApplicable(context) shouldBe true
        val model = collector.collect(context, AnalysisCache())

        val element = model.elements.single()
        element.id shouldBe "main:com.example.DemoApp"
        element.name shouldBe "DemoApp"
        element.type shouldBe ElementType.INTERFACE
        element.direction shouldBe Direction.OUTGOING
        element.metadata["kind"] shouldBe "main"
        model.relationships.single().type shouldBe RelationshipType.PROVIDES
        model.cache.classes.keys shouldContain "com.example.DemoApp"
      }

      "MainMethodCollector ignores main methods that are not public or not static" {
        val dir = tempDir()
        val classDir = dir.resolve("classes")
        // Only the exact JVM entry-point signature counts: public static void main(String[]).
        writeClass(
          classDir,
          "com/example/PackagePrivateMain",
          sampleMainClass("com/example/PackagePrivateMain", mainAccess = Opcodes.ACC_STATIC),
        )
        writeClass(
          classDir,
          "com/example/InstanceMain",
          sampleMainClass("com/example/InstanceMain", mainAccess = Opcodes.ACC_PUBLIC),
        )
        // A `main` without the `String[]` parameter is not a JVM entry point.
        writeClass(
          classDir,
          "com/example/NoArgs",
          sampleMainClass("com/example/NoArgs", descriptor = "()V"),
        )
        val context =
          Level0ProjectContext(name = "Demo", baseDir = dir, classDirs = listOf(classDir))

        MainMethodCollector().collect(context, AnalysisCache()).elements shouldBe emptyList()
      }

      "ServiceCollector no longer duplicates classes that only offer a main method" {
        val dir = tempDir()
        val classDir = dir.resolve("classes")
        writeClass(classDir, "com/example/DemoApp", sampleMainClass("com/example/DemoApp"))
        val context =
          Level0ProjectContext(name = "Demo", baseDir = dir, classDirs = listOf(classDir))

        // Entry points belong to MainMethodCollector alone; ServiceCollector stays
        // annotation-driven so the same class is not rendered twice.
        ServiceCollector().collect(context, AnalysisCache()).elements shouldBe emptyList()
      }

      "DatabaseCollector ignores test profile config files and entries" {
        val dir = tempDir()
        val resources = dir.resolve("src/main/resources")
        Files.createDirectories(resources)
        Files.writeString(
          resources.resolve("application.properties"),
          """
          spring.datasource.url=jdbc:postgresql://db.example:5432/app
          %prod.datasource.url=jdbc:postgresql://prod.example:5432/app
          %test.datasource.url=jdbc:h2:mem:testdb
          """
            .trimIndent(),
        )
        Files.writeString(
          resources.resolve("application-test.properties"),
          "spring.datasource.url=jdbc:h2:mem:testdb\n",
        )
        Files.writeString(
          resources.resolve("application-integration-test.yml"),
          "spring:\n  datasource:\n    url: jdbc:h2:mem:integration\n",
        )
        Files.writeString(
          resources.resolve("application.yml"),
          """
          spring:
            datasource:
              url: jdbc:postgresql://db.example:5432/app
          ---
          spring:
            config:
              activate:
                on-profile: test
            datasource:
              url: jdbc:h2:mem:testdb
          """
            .trimIndent(),
        )
        val context =
          Level0ProjectContext(
            name = "Demo",
            baseDir = dir,
            classpath = listOf(Path.of("postgresql-42.7.jar")),
          )
        val model = DatabaseCollector().collect(context, AnalysisCache())

        model.elements.map { it.id } shouldContain "db:jdbc:postgresql://db.example:5432/app"
        model.elements.map { it.id } shouldContain "db:jdbc:postgresql://prod.example:5432/app"
        model.elements.map { it.id }.filter { it.contains("h2:mem") } shouldBe emptyList()
        model.elements.map { it.id }.filter { it.contains("integration") } shouldBe emptyList()
      }

      "MessageQueueCollector ignores test profile config files and YAML documents" {
        val dir = tempDir()
        val resources = dir.resolve("src/main/resources")
        Files.createDirectories(resources)
        Files.writeString(
          resources.resolve("application.yml"),
          """
          spring.kafka.bootstrap-servers: prod-kafka:9092
          ---
          spring.config.activate.on-profile: test
          spring.kafka.bootstrap-servers: localhost:9092
          """
            .trimIndent(),
        )
        Files.writeString(
          resources.resolve("application-test.yml"),
          "spring.kafka.bootstrap-servers: localhost:9093\n",
        )
        Files.writeString(
          resources.resolve("application-integration-test.properties"),
          "spring.kafka.bootstrap-servers=localhost:9094\n",
        )
        val context =
          Level0ProjectContext(
            name = "Demo",
            baseDir = dir,
            classpath = listOf(Path.of("kafka-clients-3.8.0.jar")),
          )
        val model = MessageQueueCollector().collect(context, AnalysisCache())

        model.elements.map { it.id } shouldContain "mq:Kafka:prod-kafka:9092"
        model.elements.map { it.name } shouldNotContain "localhost:9092"
        model.elements.map { it.name } shouldNotContain "localhost:9093"
        model.elements.map { it.name } shouldNotContain "localhost:9094"
      }

      "Level0ProjectContext ignores classes in test output directories" {
        val dir = tempDir()
        val mainClasses = dir.resolve("build/classes/java/main")
        val testClasses = dir.resolve("build/classes/java/test")
        writeClass(mainClasses, "com/example/Prod", sampleClass("com/example/Prod"))
        writeClass(testClasses, "com/example/ProdTest", sampleClass("com/example/ProdTest"))
        val context =
          Level0ProjectContext(
            name = "Demo",
            baseDir = dir,
            classDirs = listOf(mainClasses, testClasses),
          )

        context.classFiles().map { it.fileName.toString() } shouldBe listOf("Prod.class")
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

      "PluginExtensionsCollector parses actions and extension points from plugin.xml" {
        val dir = tempDir()
        val manifest = dir.resolve("src/main/resources/META-INF")
        Files.createDirectories(manifest)
        Files.writeString(
          manifest.resolve("plugin.xml"),
          """
          <idea-plugin>
            <actions>
              <action id="Demo.Run" class="com.example.RunAction" />
              <action id="Demo.Show" class="com.example.ShowAction" />
            </actions>
            <extensions defaultExtensionNs="com.intellij">
              <fileEditorProvider implementation="com.example.EditorProvider" />
              <projectConfigurable instance="com.example.SettingsPanel" />
              <notificationGroup id="Demo" displayType="BALLOON" />
            </extensions>
          </idea-plugin>
          """
            .trimIndent(),
        )
        val context = Level0ProjectContext("Demo", dir)
        val collector = PluginExtensionsCollector()

        collector.isApplicable(context) shouldBe true
        val model = collector.collect(context, AnalysisCache())

        model.elements.map { it.id } shouldContainAll
          listOf(
            "action:Demo.Run",
            "action:Demo.Show",
            "extension:fileEditorProvider:com.example.EditorProvider",
            "extension:projectConfigurable:com.example.SettingsPanel",
            "extension:notificationGroup:Demo",
          )
        val runAction = model.elements.first { it.id == "action:Demo.Run" }
        runAction.name shouldBe "Demo.Run"
        runAction.metadata["className"] shouldBe "com.example.RunAction"
        model.elements
          .first { it.id == "extension:fileEditorProvider:com.example.EditorProvider" }
          .type shouldBe ElementType.INTERFACE
        model.elements.first { it.id == "extension:notificationGroup:Demo" }.name shouldBe
          "notificationGroup"
        model.relationships
          .map { Triple(it.from, it.to, it.type) }
          .shouldContain(Triple(SYSTEM_ELEMENT_ID, "action:Demo.Run", RelationshipType.PROVIDES))
        model.relationships
          .map { Triple(it.from, it.to, it.type) }
          .shouldContain(
            Triple(
              SYSTEM_ELEMENT_ID,
              "extension:fileEditorProvider:com.example.EditorProvider",
              RelationshipType.PROVIDES,
            ),
          )
      }

      "PluginExtensionsCollector is inert without a plugin.xml manifest" {
        val dir = tempDir()
        val context = Level0ProjectContext("Demo", dir)

        PluginExtensionsCollector().isApplicable(context) shouldBe false
        PluginExtensionsCollector().collect(context, AnalysisCache()).elements shouldBe emptyList()
      }
    },
  )
