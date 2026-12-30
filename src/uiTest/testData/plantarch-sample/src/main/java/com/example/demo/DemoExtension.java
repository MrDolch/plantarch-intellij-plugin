package com.example.demo;

/** Demonstrates inheritance (EXTENDS edge). */
public class DemoExtension extends DemoBase {

  public void extensionMethod() {
    // Call inherited method
    baseMethod();
    System.out.println("Extension method");
  }
}