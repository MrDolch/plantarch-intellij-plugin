package com.example.demo;

/** Demonstrates try-catch blocks (INSN_TYPE edge from exception handling). */
public class DemoTryCatch {

  public void methodWithTryCatch() {
    try {
      riskyMethod();
    } catch (DemoException e) {
      // INSN_TYPE edge to DemoException
      System.out.println("Caught: " + e.getMessage());
    } catch (Exception e) {
      // INSN_TYPE edge to Exception
      System.out.println("Caught generic: " + e.getMessage());
    }
  }

  private void riskyMethod() throws DemoException {
    throw new DemoException("Risky operation failed");
  }
}