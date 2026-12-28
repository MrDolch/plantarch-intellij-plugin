package com.example.demo;

import java.util.ArrayList;
import java.util.List;

/** Simple collaborator so the dependency diagram has more than one node. */
@DemoServiceAnnotation("demo")
public class DemoService {

  private final List<String> names = new ArrayList<>();

  public String greet(String name) {
    return "Hello, " + name + "!";
  }

  public List<String> getNames() {
    return names;
  }

  public void process(String name) {
    // Method call and field access
    System.out.println("Processing: " + name);
  }
}