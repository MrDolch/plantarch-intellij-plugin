package com.github.mrdolch.plantarchintellijplugin.level0

import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

/** Lightweight bytecode view used by the Level-0 collectors. */
data class ParsedClass(
  val name: String,
  val packageName: String,
  val simpleName: String,
  val isInterface: Boolean,
  val superClass: String?,
  val interfaces: List<String>,
  val annotations: List<String>,
  val stringConstants: List<String>,
  val referencedOwners: Set<String>,
  val hasStaticMain: Boolean = false,
)

internal object Level0Bytecode {
  private const val OPTIONS = ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES

  fun parse(path: Path): ParsedClass? = runCatching {
    Files.newInputStream(path).use { parse(it) }
  }
    .getOrNull()

  fun parse(input: InputStream): ParsedClass {
    val strings = linkedSetOf<String>()
    val owners = linkedSetOf<String>()
    val annotations = linkedSetOf<String>()
    var hasStaticMain = false
    var result: ParsedClass? = null

    fun collectDescriptor(descriptor: String) {
      runCatching { Type.getType(descriptor).className }.getOrNull()?.let { annotations += it }
    }

    val visitor =
      object : ClassVisitor(Opcodes.ASM9) {
        override fun visit(
          version: Int,
          access: Int,
          name: String,
          signature: String?,
          superName: String?,
          interfaces: Array<out String>?,
        ) {
          val fullName = name.replace('/', '.')
          result =
            ParsedClass(
              name = fullName,
              packageName = fullName.substringBeforeLast('.', ""),
              simpleName = fullName.substringAfterLast('.'),
              isInterface = (access and Opcodes.ACC_INTERFACE) != 0,
              superClass = superName?.replace('/', '.'),
              interfaces = interfaces?.map { it.replace('/', '.') }.orEmpty(),
              annotations = emptyList(),
              stringConstants = emptyList(),
              referencedOwners = emptySet(),
            )
        }

        override fun visitAnnotation(descriptor: String, visible: Boolean): AnnotationVisitor? {
          collectDescriptor(descriptor)
          return object : AnnotationVisitor(Opcodes.ASM9) {
            override fun visitAnnotation(name: String?, desc: String?): AnnotationVisitor? {
              desc?.let(::collectDescriptor)
              return null
            }

            override fun visitEnum(name: String?, desc: String?, value: String?) {
              desc?.let(::collectDescriptor)
            }
          }
        }

        override fun visitField(
          access: Int,
          name: String,
          descriptor: String,
          signature: String?,
          value: Any?,
        ): FieldVisitor {
          if (value is String) strings += value
          return object : FieldVisitor(Opcodes.ASM9) {}
        }

        override fun visitMethod(
          access: Int,
          name: String,
          descriptor: String,
          signature: String?,
          exceptions: Array<out String>?,
        ): MethodVisitor {
          if (
            name == "main" &&
              (access and Opcodes.ACC_PUBLIC) != 0 &&
              (access and Opcodes.ACC_STATIC) != 0 &&
              descriptor == "([Ljava/lang/String;)V"
          ) {
            hasStaticMain = true
          }
          return object : MethodVisitor(Opcodes.ASM9) {
            override fun visitLdcInsn(value: Any?) {
              if (value is String) strings += value
            }

            override fun visitTypeInsn(opcode: Int, type: String?) {
              type?.replace('/', '.')?.let { owners += it }
            }

            override fun visitMethodInsn(
              opcode: Int,
              owner: String,
              name: String,
              descriptor: String,
              isInterface: Boolean,
            ) {
              owners += owner.replace('/', '.')
            }

            override fun visitFieldInsn(
              opcode: Int,
              owner: String,
              name: String,
              descriptor: String,
            ) {
              owners += owner.replace('/', '.')
            }
          }
        }
      }

    ClassReader(input).accept(visitor, OPTIONS)

    return requireNotNull(result) { "Not a class file" }
      .copy(
        annotations = annotations.toList(),
        stringConstants = strings.toList(),
        referencedOwners = owners,
        hasStaticMain = hasStaticMain,
      )
  }
}
