package com.example.demo;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Demonstrates field types (FIELD_TYPE edge). */
public class DemoFieldTypes {

  private String stringField;
  private Integer integerField;
  private List<String> listField;
  private Map<String, Integer> mapField;
  private Set<DemoEnum> setField;
  private DemoService serviceField;

  public void useFields() {
    // Field access (FIELD_ACCESS edge)
    System.out.println(stringField);
    System.out.println(integerField);
    System.out.println(listField);
    System.out.println(mapField);
    System.out.println(setField);
    System.out.println(serviceField);
  }
}