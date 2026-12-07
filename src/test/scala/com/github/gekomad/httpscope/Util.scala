package com.github.gekomad.httpscope

import cats.effect.IO
import cats.effect.kernel.Resource.fromAutoCloseable
import scala.io.Source

object Util {

  val pathResourcesTest: String = "./src/test/resources"

  def fetchFile(file: String): IO[String] = {
    val sep = if (file.startsWith("/")) "" else "/"
    fromAutoCloseable(IO(Source.fromFile(s"$pathResourcesTest$sep$file")))
      .use(source => IO(source.getLines().mkString))
  }

}
