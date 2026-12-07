package com.github.gekomad.httpscope.util.toml

import com.github.gekomad.httpscope.util.Misc.exit

object MinimalToml {

  def parse(input: String): Map[String, String] = {
    var section = ""
    var result  = Map.empty[String, String]

    input.linesIterator.foreach { raw =>
      val line = raw.takeWhile(_ != '#').trim

      if (line.nonEmpty) {
        if (line.startsWith("[") && line.endsWith("]")) {
          section = line.substring(1, line.length - 1).trim
        } else {
          val idx = line.indexOf('=')

//          require(idx > 0, s"Invalid TOML line: $raw")
          if (idx <= 0)
            exit(s"Fatal error Invalid TOML line: $raw")
          val key   = line.substring(0, idx).trim
          val value = line.substring(idx + 1).trim

          val fullKey =
            if (section.isEmpty) key
            else s"$section.$key"

          val parsed: String =
            if (value.startsWith("\"") && value.endsWith("\"")) {
              value.substring(1, value.length - 1)
            } else value

          result = result.updated(fullKey, parsed)
        }
      }
    }

    result
  }
}
