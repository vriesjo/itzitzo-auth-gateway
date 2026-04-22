package nl.itzitzo.auth.gateway

object TestJohan {
  fun performAction(
    input: String,
    onComplete: (String) -> Unit,
  ) {
    // Perform some action
    println(input)
    onComplete("Action completed")
  }

  @JvmStatic
  fun main(args: Array<String>) {
    performAction("Hello, Johan!") { result ->
      println(result)
    }
  }
}
