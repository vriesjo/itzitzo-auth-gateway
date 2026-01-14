package nl.itzitzo.auth.gateway.session

import com.example.jooq.generated.tables.Sessions
import org.jooq.DSLContext
import org.springframework.stereotype.Repository

@Repository
class SessionRepository(
  private val dsl: DSLContext,
) {
  fun deleteSession(sessionKey: String): Int {
    dsl
      .deleteFrom(Sessions.SESSIONS)
      .where(Sessions.SESSIONS.SESSIONKEY.eq(sessionKey))
      .execute()
    return 1
  }
}
