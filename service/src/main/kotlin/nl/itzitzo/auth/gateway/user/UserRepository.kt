package nl.itzitzo.auth.gateway.user

import com.example.jooq.generated.tables.Users
import com.example.jooq.generated.tables.records.UsersRecord
import nl.itzitzo.auth.gateway.utils.hashPassword
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
class UserRepository(
  private val dsl: DSLContext,
) {
  fun deleteUser(userId: Int): Int =
    dsl
      .deleteFrom(Users.USERS)
      .where(Users.USERS.ID.eq(userId))
      .execute()

  fun createUser(
    email: String,
    password: String,
  ): Int =
    dsl
      .insertInto(Users.USERS)
      .set(Users.USERS.USERNAME, email)
      .set(Users.USERS.EMAIL, email)
      .set(Users.USERS.PASSWORD, hashPassword(password))
      .set(Users.USERS.VERIFIED, false)
      .set(Users.USERS.CREATED_AT, LocalDateTime.now())
      .execute()

  fun findUserById(userId: Int): Users? =
    dsl
      .select(Users.USERS.ID)
      .from(Users.USERS)
      .where(Users.USERS.ID.eq(userId))
      .fetchOneInto(Users::class.java)

  fun findUserByEmail(email: String): UsersRecord? =
    dsl
      .select(
        Users.USERS.ID,
        Users.USERS.USERNAME,
        Users.USERS.EMAIL,
        Users.USERS.PASSWORD,
        Users.USERS.VERIFIED,
        Users.USERS.CREATED_AT,
      ).from(Users.USERS)
      .where(Users.USERS.EMAIL.eq(email))
      .fetchOneInto(UsersRecord::class.java)
}
