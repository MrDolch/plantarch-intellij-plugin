package com.github.mrdolch.plantarchintellijplugin.asm

import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/**
 * Cache for [Containers] indexed by library and class paths.
 *
 * Rebuilding the container index (walking directories, opening JARs, enumerating
 * entries) is expensive and repeated on every render when only UI options change.
 * This cache reuses the indexed [Containers] across renders as long as the set of
 * library and class paths stays the same.
 */
object ContainersCache {
  private data class CacheKey(val libraryPaths: Set<Path>, val classPaths: Set<Path>)

  private val cache = ConcurrentHashMap<CacheKey, Containers>()

  /**
   * Returns a [Containers] instance for the given paths, building and caching it on first use.
   */
  fun get(libraryPaths: Set<Path>, classPaths: Set<Path>): Containers {
    val key = CacheKey(libraryPaths, classPaths)
    return cache.computeIfAbsent(key) {
      val containers = Containers()
      libraryPaths.forEach { containers.addLibrary(it) }
      classPaths.forEach { containers.addLibrary(it) }
      containers
    }
  }

  /**
   * Clears the cache. Call when the classpath changes (e.g. after a rebuild).
   */
  fun clear() {
    cache.clear()
  }
}