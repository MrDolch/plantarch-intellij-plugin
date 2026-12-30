package com.example.demo;

/** Demonstrates static methods and fields (static member annotations). */
public class DemoStatic {

  public static String staticField = "Static";

  public static void staticMethod() {
    System.out.println("Static method");
  }

  public static final int CONSTANT = 42;

  public void instanceMethod() {
    // Access static members
    System.out.println(staticField);
    staticMethod();
    System.out.println(CONSTANT);
  }
}