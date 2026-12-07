package com.github.gekomad.httpscope.env

import com.github.gekomad.httpscope.env.*
import com.github.gekomad.httpscope.util.Misc.exit
import org.slf4j.{Logger, LoggerFactory}

case class Env(propertiesConfig: PropertiesTrait)

object Env {
  private val log: Logger = LoggerFactory.getLogger(this.getClass)

  val env: Env = sys.props.get("conf") match {
    case None =>
      log.error("Error use -Dconf=file.conf")
      exit()
    case Some(fileName) => Env(PropertiesTrait(fileName))
  }

}
