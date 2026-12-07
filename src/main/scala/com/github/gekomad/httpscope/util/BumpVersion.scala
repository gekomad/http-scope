package com.github.gekomad.httpscope.util

import cats.effect.IO
import cats.effect.Resource.fromAutoCloseable
import scala.io.Source

object BumpVersion {
  /*
    reads version from build.sbt
   */
  val appVersion: IO[String] = fromAutoCloseable(IO.blocking(Source.fromFile("build.sbt")))
    .use { source =>
      val string  = source.getLines().mkString
      val pattern = """.*version\s*:=\s*"(.+?)"\s*""".r
      pattern.findFirstMatchIn(string).map(_.group(1)) match {
        case Some(value) => IO(value)
        case None        => IO.raiseError(new Exception("error on reading build.sbt"))
      }
    }

}
