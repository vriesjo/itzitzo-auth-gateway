package nl.itzitzo.auth.gateway

data class UserSummaryResponse(
  val activeUsers: Int = 0,
  val expiredSignups: Int = 0,
)
