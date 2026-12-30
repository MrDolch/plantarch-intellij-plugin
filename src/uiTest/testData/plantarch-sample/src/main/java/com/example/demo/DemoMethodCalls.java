package com.example.demo;

/** Demonstrates method call (METHOD_CALL edge). */
public class DemoMethodCalls {

  private final DemoService service = new DemoService();
  private final DemoBase base = new DemoBase();
  private final DemoEnum enumValue = DemoEnum.VALUE_1;

  public void callMethods() {
    // METHOD_CALL edges
    service.greet("World");
    service.getNames();
    service.process("test");

    base.baseMethod();

    enumValue.enumMethod();
  }
}