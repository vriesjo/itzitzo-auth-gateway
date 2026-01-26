package nl.itzitzo.auth.gateway.user.beans

data class PaginatedResult<T>(
  val items: List<T>,
  val totalCount: Int,
  val page: Int,
  val pageSize: Int,
  val totalPages: Int,
)
