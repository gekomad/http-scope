package com.github.gekomad.httpscope.util

object StringUtil {
  extension (s: String) {
    def toOption: Option[String] = Option.when(!s.isBlank)(s.trim)
  }
}
