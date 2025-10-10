package nl.itzitzo.auth.gateway.user

import com.example.jooq.generated.tables.Users
import com.example.jooq.generated.tables.records.UsersRecord
import org.jooq.DSLContext
import org.springframework.stereotype.Repository

@Repository
class UserRepository(
  private val dsl: DSLContext,
) {
  fun findUserById(userId: Int): Users? =
    dsl
      .select(Users.USERS.ID)
      .from(Users.USERS)
      .where(Users.USERS.ID.eq(userId))
      .fetchOneInto(Users::class.java)

  fun findUserByEmail(email: String): UsersRecord? =
    dsl
      .select(Users.USERS.ID, Users.USERS.EMAIL, Users.USERS.PASSWORD)
      .from(Users.USERS)
      .where(Users.USERS.EMAIL.eq(email))
      .fetchOneInto(UsersRecord::class.java)
}
