package com.example.demo;

/** Demonstrates instruction type (INSN_TYPE edge) via instanceof and cast. */
public class DemoInstructionTypes {

  public void checkType(Object obj) {
    // INSN_TYPE edges from instanceof and cast
    if (obj instanceof String) {
      String s = (String) obj;
      System.out.println(s);
    }

    if (obj instanceof Integer) {
      Integer i = (Integer) obj;
      System.out.println(i);
    }

    // INSN_TYPE from new instance
    DemoService service = new DemoService();
    System.out.println(service);
  }
}