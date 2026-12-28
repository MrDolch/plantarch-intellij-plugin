package com.example.demo;

/** Demonstrates various member visibilities and static/abstract members. */
public class DemoMembers {

  public String publicField;
  protected int protectedField;
  String packageField;
  private boolean privateField;

  public static String staticField;

  public void publicMethod() {
    System.out.println("Public method");
  }

  protected void protectedMethod() {
    System.out.println("Protected method");
  }

  void packageMethod() {
    System.out.println("Package method");
  }

  private void privateMethod() {
    System.out.println("Private method");
  }

  public static void staticMethod() {
    System.out.println("Static method");
  }
}