package com.github.gekomad.httpscope.gui

import cats.effect.IO
import com.github.gekomad.smartClient4s.util.PloggerIO
import com.github.gekomad.smartClient4s.model.FEcontext
import io.circe.Json
import com.github.gekomad.httpscope.Config
import com.github.gekomad.httpscope.nosql.Nosql
import java.util.UUID

object Queries {
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)
  private given Option[FEcontext]        = None
  private def extractText(aa: Option[(Option[Json], Option[String])]): Json | String =
    aa match {
      case Some((Some(json), None))      => json
      case Some((None, Some(xml)))       => xml
      case Some((Some(json), Some(xml))) => s"${json.spaces4} $xml}"
      case _                             => ""
    }
  def getRequestJson(id: UUID)(implicit config: Config): IO[String] =
    logger.debug(s"""${extractText(Some((None, Some(id.toString))))}""") *>
      Nosql.fetchRequestPayload(id)

  def getResponseJson(id: UUID)(implicit config: Config): IO[String]  = Nosql.fetchResponsePayload(id)
  def getDomains(implicit config: Config): IO[List[(String, String)]] = Nosql.getDomains

}
