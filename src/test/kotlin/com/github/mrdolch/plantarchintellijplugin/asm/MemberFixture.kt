package com.github.mrdolch.plantarchintellijplugin.asm

/**
 * Fixture für [ClassDependencyCollectorTest]: Members mit definierten JVM-Flags
 * (public static final, public abstract, private, Konstruktor).
 */
interface MemberMarker

abstract class MemberFixture : MemberMarker {
    companion object {
        const val VERSION = "1"
    }

    @Suppress("unused") abstract fun doWork(): String

    @Suppress("unused") private fun helper(): Int = 1
}