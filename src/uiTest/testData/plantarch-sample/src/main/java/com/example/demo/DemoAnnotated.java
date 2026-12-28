package com.example.demo;

/** Demonstrates annotation usage (ANNOTATION edge). */
@DemoAnnotation("test")
public class DemoAnnotated {

  public void annotatedMethod() {
    System.out.println("Annotated method");
  }
}