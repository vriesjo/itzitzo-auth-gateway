package nl.itzitzo.auth.gateway.util

fun constructSessionKey(cookieValue: String): String =
  if (cookieValue.contains("cookie-session:")) {
    cookieValue
  } else {
    "cookie-session:$cookieValue"
  }
