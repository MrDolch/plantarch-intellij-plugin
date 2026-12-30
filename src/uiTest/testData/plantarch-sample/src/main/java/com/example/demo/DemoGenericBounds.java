package com.example.demo;

/** Demonstrates generic bounds (GENERIC edge with type parameter bounds). */
public class DemoGenericBounds<T extends DemoBase & DemoInterface> {

  private T value;

  public T getValue() {
    return value;
  }

  public void setValue(T value) {
    this.value = value;
  }
}