package com.example.demo;

import java.util.List;

/** Entry point of the sample project analyzed by the PlantArch UI tests. */
public class DemoApp {

  private final DemoService service = new DemoService();

  public static void main(String[] args) {
    new DemoApp().run();
  }

  public void run() {
    String greeting = service.greet("World");
    System.out.println(greeting);
    
    // Demonstrates field access, method calls, and generics
    List<String> names = service.getNames();
    for (String name : names) {
      service.process(name);
    }
  }
}