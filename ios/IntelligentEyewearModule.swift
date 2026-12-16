import ExpoModulesCore

public class IntelligentEyewearModule: Module {
  public func definition() -> ModuleDefinition {
    Name("IntelligentEyewear")

    Events("onChange")

    Constant("PI") {
      Double.pi
    }

    Function("hello") {
      return "Hello world! 👋"
    }

    AsyncFunction("setValueAsync") { (value: String) in
      self.sendEvent("onChange", [
        "value": value
      ])
    }
  }
}
