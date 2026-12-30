package com.example.demo;

/** Demonstrates record (RECORD in Java 16+). */
public record DemoRecord(String name, int value) {

  public void recordMethod() {
    System.out.println("Record method: " + name);
  }
}