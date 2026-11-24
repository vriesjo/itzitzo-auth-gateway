package nl.itzitzo.auth.gateway.util

import org.slf4j.Logger
import org.slf4j.LoggerFactory

interface Logging {
  fun <T : Logging> T.logger(): Logger = LoggerFactory.getLogger(javaClass)
}
