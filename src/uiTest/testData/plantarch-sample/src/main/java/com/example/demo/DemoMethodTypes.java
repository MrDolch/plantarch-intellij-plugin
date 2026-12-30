package com.example.demo;

import java.util.List;

/** Demonstrates method parameter and return types (METHOD_PARAM, METHOD_RET edges). */
public class DemoMethodTypes {

  public String stringMethod(String param) {
    return param;
  }

  public Integer integerMethod(Integer param) {
    return param;
  }

  public List<String> listMethod(List<String> param) {
    return param;
  }

  public DemoService serviceMethod(DemoService param) {
    return param;
  }

  public DemoEnum enumMethod(DemoEnum param) {
    return param;
  }
}