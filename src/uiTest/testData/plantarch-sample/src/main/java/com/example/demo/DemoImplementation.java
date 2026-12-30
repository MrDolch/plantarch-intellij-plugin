package com.example.demo;

/** Demonstrates interface implementation (IMPLEMENTS edge). */
public class DemoImplementation extends DemoBase implements DemoInterface {

  @Override
  public void interfaceMethod() {
    System.out.println("Interface method implemented");
  }
}