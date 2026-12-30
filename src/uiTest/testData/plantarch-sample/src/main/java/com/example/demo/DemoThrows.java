package com.example.demo;

/** Demonstrates method that throws exception (METHOD_RET edge). */
public class DemoThrows {

  public void throwingMethod() throws DemoException {
    throw new DemoException("Test exception");
  }
}