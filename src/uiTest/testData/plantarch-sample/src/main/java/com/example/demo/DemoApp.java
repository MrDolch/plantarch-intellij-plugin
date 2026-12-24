package com.example.demo;

/**
 * Entry point of the sample project analyzed by the PlantArch UI tests.
 * DemoApp depends on DemoService, so the rendered diagram contains at
 * least two classes and one dependency edge.
 */
public class DemoApp {

  private final DemoService service = new DemoService();

  public static void main(String[] args) {
    new DemoApp().run();
  }

  public void run() {
    String greeting = service.greet("World");
    System.out.println(greeting);
  }
}
