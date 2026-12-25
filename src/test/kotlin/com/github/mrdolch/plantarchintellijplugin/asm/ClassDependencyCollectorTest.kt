package com.github.mrdolch.plantarchintellijplugin.asm

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import java.nio.file.Path

/**
 * Loads the compiled [MemberFixture] from disk and verifies that members are
 * stored together with their Java modifiers (visibility, static, abstract, ...)
 * instead of bare names.
 */
class ClassDependencyCollectorTest :
    StringSpec({

      "collects members with their Java modifiers" {
        val fixturePackage =
            Path.of("build/classes/kotlin/test/com/github/mrdolch/plantarchintellijplugin/asm")
        val deps = Asm.scanClassPath(Containers(), setOf(fixturePackage))

        val fixture =
            deps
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
    })