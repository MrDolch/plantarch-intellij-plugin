package com.example.demo;

/** Demonstrates generic types (GENERIC edge). */
public class DemoGeneric<T> {

  private T value;

  public T getValue() {
    return value;
  }

  public void setValue(T value) {
    this.value = value;
  }

  public <U> U genericMethod(U input) {
    return input;
  }
}