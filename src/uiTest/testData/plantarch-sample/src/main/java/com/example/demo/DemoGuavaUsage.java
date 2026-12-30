package com.example.demo;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;

/** Demonstrates Guava library usage (JAR container edges). */
public class DemoGuavaUsage {

  public void useGuava() {
    // ImmutableList
    ImmutableList<String> list = ImmutableList.of("a", "b", "c");

    // ImmutableMap
    ImmutableMap<String, Integer> map = ImmutableMap.of("one", 1, "two", 2);

    // ImmutableSet
    ImmutableSet<Integer> set = ImmutableSet.of(1, 2, 3);

    System.out.println(list.size() + map.size() + set.size());
  }
}