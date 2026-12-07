package com.github.gekomad.httpscope.util

import cats.effect.IO
import fs2.*
import fs2.io.file.*
import org.slf4j.{Logger, LoggerFactory}

object Misc {
  private val log: Logger = LoggerFactory.getLogger(this.getClass)
  def exit(err: String): Nothing = {
    log.error(err)
    exit()
  }

//  def error(err: String): Nothing = exit(s"Fatal error in $err")

  def exit(): Nothing = {
    System.exit(0)
    throw new Exception()
  }
  def deleteFile(filePath: String): IO[Unit] = Files[IO].delete(Path(filePath)).handleErrorWith(_ => IO(()))
}
