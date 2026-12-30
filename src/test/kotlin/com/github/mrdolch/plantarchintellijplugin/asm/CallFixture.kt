package com.github.mrdolch.plantarchintellijplugin.asm

/**
 * Fixture für [ClassDependencyCollectorTest]: eine Klasse "uses" eine andere,
 * indem sie eine Methode der anderen Klasse aufruft (DepKind.METHOD_CALL).
 * Bewusst ohne Konstruktoren, damit keine <init>-Kanten auf [CallTarget]
 * entstehen (der implizite Object.<init>-super()-Aufruf bleibt).
 */
class CallTarget {
    fun ping(): String = "pong"
}

class CallSource {
    @Suppress("unused")
    fun trigger(target: CallTarget): String = target.ping()

    /** Kotlin-Inline-Lambda: Der Body wird in die aufrufende Methode einliniert. */
    @Suppress("unused")
    fun inlineLambda(target: CallTarget) {
        listOf(1).forEach { target.ping() }
    }

    /** java.util.List.forEach erwartet einen Consumer – hier SAM-Conversion. */
    @Suppress("unused")
    fun samLambda(targets: java.util.List<CallTarget>) {
        targets.forEach { it.ping() }
    }

    /**
     * Explizite SAM-Conversion auf eine Java-Funktions-Schnittstelle. Der Consumer
     * wird bewusst NICHT direkt aufgerufen (kein consumer.accept(...)), damit die
     * einzige "accept"-Quelle der Test-Assertion die Indy-Maschinerie wäre.
     */
    @Suppress("unused")
    fun samConversion(): java.util.function.Consumer<CallTarget> =
        java.util.function.Consumer<CallTarget> { it.ping() }
}

/**
 * Fixture für Method-Refs: [CallTarget.ping] wird nur als Reference übergeben
 * (kein direkter Aufruf) – die METHOD_CALL-Kante darf nur aus der Reference
 * entstehen und muss dann "ping" heißen, nicht der SAM-Name "accept".
 */
class CallSourceRef {
    @Suppress("unused")
    fun viaMethodRef(targets: java.util.List<CallTarget>) {
        val consumer = java.util.function.Consumer<CallTarget>(CallTarget::ping)
        targets.forEach(consumer)
    }
}