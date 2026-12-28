package com.example.demo;

/** Demonstrates library dependencies (JAR container edges). */
public class DemoLibraryUsage {

  public void useLibraries() {
    // java.util collections (library dependency)
    java.util.List<String> list = new java.util.ArrayList<>();
    java.util.Map<String, Integer> map = new java.util.HashMap<>();
    java.util.Set<Integer> set = new java.util.HashSet<>();

    // java.io (library dependency)
    try {
      java.io.StringWriter writer = new java.io.StringWriter();
      writer.write("test");
    } catch (java.io.IOException e) {
      e.printStackTrace();
    }

    // java.time (library dependency)
    java.time.LocalDateTime now = java.time.LocalDateTime.now();
    java.time.Duration duration = java.time.Duration.ofDays(1);

    System.out.println(list.size() + map.size() + set.size());
    System.out.println(now + duration);
  }
}