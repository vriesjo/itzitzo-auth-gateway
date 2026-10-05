package nl.itzitzo.auth.gateway.user.infra.hibernate

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(name = "users")
class UserJpaEntity(
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id")
  var id: Int? = null,
  @Column(name = "username", nullable = false)
  var username: String,
  @Column(name = "email", nullable = false)
  var email: String,
  @Column(name = "password", nullable = false)
  var password: String,
  @Column(name = "verified")
  var verified: Boolean? = false,
  @Column(name = "created_at")
  var createdAt: LocalDateTime? = null,
) {
  constructor() : this(null, "", "", "", false, null)
}
