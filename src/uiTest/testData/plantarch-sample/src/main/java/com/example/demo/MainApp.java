package com.example.demo;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Main application class that demonstrates all PlantArch diagram features in one place.
 * 
 * Features covered:
 * - Class types: abstract, enum, annotation, record, interface
 * - Inheritance (EXTENDS) and implementation (IMPLEMENTS)
 * - Generics with bounds (GENERIC)
 * - Field types (FIELD_TYPE) and field access (FIELD_ACCESS)
 * - Method parameters and return types (METHOD_PARAM, METHOD_RET)
 * - Method calls (METHOD_CALL)
 * - Instruction types (INSN_TYPE via instanceof/cast/new)
 * - Annotations (ANNOTATION)
 * - Exceptions (METHOD_RET via throws, INSN_TYPE via catch)
 * - Member visibilities (+/-/#/~), static/abstract members
 * - Marker interfaces
 * - Library dependencies (JAR containers: Guava)
 */
@DemoAnnotation("god-class")
public class MainApp extends DemoBase implements DemoInterface {

  // Field types (FIELD_TYPE) and field access (FIELD_ACCESS)
  private String stringField;
  protected Integer integerField;
  List<String> packageField;
  private Map<String, DemoService> serviceMap = new HashMap<>();
  private Set<DemoEnum> enumSet = new HashSet<>();
  
  // Library dependencies (JAR container: Guava)
  private ImmutableList<String> guavaList = ImmutableList.of("a", "b", "c");
  
  // Generic fields (GENERIC)
  private DemoGeneric<String> genericField;
  private DemoGenericBounds<DemoImplementation> boundedGenericField;

  // Public method with various parameter and return types
  public String godMethod(
      String param1,
      Integer param2,
      List<String> param3,
      Map<String, Integer> param4,
      DemoService param5,
      DemoEnum param6) throws DemoException {
    
    // Field access (FIELD_ACCESS)
    System.out.println(stringField);
    System.out.println(integerField);
    System.out.println(packageField);
    System.out.println(serviceMap);
    System.out.println(enumSet);
    System.out.println(guavaList);
    
    // Method calls (METHOD_CALL)
    param5.greet(param1);
    param6.enumMethod();
    
    // Instruction types (INSN_TYPE via instanceof/cast)
    if (param2 instanceof Integer) {
      Integer casted = (Integer) param2;
      System.out.println(casted);
    }
    
    // Exception handling (INSN_TYPE via catch, METHOD_RET via throws)
    try {
      riskyMethod();
    } catch (DemoException e) {
      System.out.println("Caught: " + e.getMessage());
    }
    
    return param1;
  }

  // Interface method implementation (IMPLEMENTS)
  @Override
  public void interfaceMethod() {
    System.out.println("Interface method implemented");
  }

  // Abstract method from DemoAbstract is not overridden here because MainApp
  // extends DemoBase (not DemoAbstract). The abstract feature is demonstrated
  // by DemoAbstractExtension instead.

  // Static members with {static} annotation
  public static String staticField = "Static";
  
  public static void staticMethod() {
    System.out.println("Static method");
  }

  // Protected method with visibility marker (#)
  protected void protectedMethod() {
    System.out.println("Protected method");
  }

  // Package-private method with visibility marker (~)
  void packageMethod() {
    System.out.println("Package method");
  }

  // Private method with visibility marker (-)
  private void privateMethod() {
    System.out.println("Private method");
  }

  // Method that throws exception (METHOD_RET edge)
  private void riskyMethod() throws DemoException {
    throw new DemoException("Risky operation failed");
  }

  // Method with generic parameters and return type (GENERIC)
  public <T> T genericMethod(T input) {
    return input;
  }

  // Method that uses marker interface
  public void useMarker(DemoMarker marker) {
    System.out.println("Using marker: " + marker);
  }

  // Method that creates new instances (INSN_TYPE via new)
  public void createInstances() {
    DemoService service = new DemoService();
    DemoAbstractExtension abstractExt = new DemoAbstractExtension();
    DemoImplementation impl = new DemoImplementation();
    DemoRecord record = new DemoRecord("test", 42);

    System.out.println(service.toString());
    System.out.println(abstractExt.toString());
    System.out.println(impl.toString());
    System.out.println(record.toString());
  }
}