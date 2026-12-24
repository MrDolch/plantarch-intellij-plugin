package com.example.demo;

/** Simple collaborator so the dependency diagram has more than one node. */
public class DemoService {

  public String greet(String name) {
    return "Hello, " + name + "!";
  }
}
