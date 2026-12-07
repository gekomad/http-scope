package com.github.gekomad.httpscope.services

import cats.effect.IO
import com.github.gekomad.smartClient4s.model.{BasicToken, UriAndOpt}
import com.github.gekomad.smartClient4s.util.Retry
import io.circe.Json
import com.github.gekomad.httpscope.Config
import com.github.gekomad.httpscope.env.Env
import com.github.gekomad.httpscope.routes.Routes.credentialsAdmin
import com.github.gekomad.httpscope.util.{BumpVersion, Net}
import org.http4s.Method.GET
import org.http4s.Status.Ok
import org.http4s.Uri
import com.github.gekomad.smartClient4s.model.FEcontext
import java.time.LocalDateTime
import java.util.UUID
import scala.concurrent.duration.DurationInt

object CheckHealth {
  private given Retry             = Retry(2, 1.second)
  private given Option[FEcontext] = None
  case class CacheStatistics(name: String, estimatedSize: Long)
  case class HealthServices(
    version: String,
    starting: LocalDateTime,
    error: Boolean,
    services: List[Service],
    caches: List[CacheStatistics]
  )
  case class Service(name: String, error: Boolean)

  private def checkRoute(implicit config: Config): IO[Boolean] = {
    val rand = UUID.randomUUID.toString
    val uri =
      UriAndOpt(
        uri = Uri.unsafeFromString(s"http://127.0.0.1:${Env.env.propertiesConfig.httpPort}/admin/ping/$rand"),
        basicToken = Some(BasicToken(credentialsAdmin.head))
      )

    config.httpClient
      .call[Unit, Json](uri, GET)
      .flatMap(s => if (s._2 == Ok && s._1.spaces2.contains(s"pong $rand")) IO(true) else IO(false))
  }

  def check(implicit config: Config): IO[HealthServices] = {

    for {
      version     <- BumpVersion.appVersion
      checkRoute1 <- checkRoute
      caches <- {
        for {
          a <- config.caches.logChildrenCache.estimatedSize
          b <- config.caches.logIndexCache.estimatedSize
          c <- config.httpClient.estimatedSize
        } yield List(
          CacheStatistics(config.caches.logChildrenCache.cacheName.getOrElse("<none>"), a),
          CacheStatistics(config.caches.logIndexCache.cacheName.getOrElse("<none>"), b),
          CacheStatistics(config.httpClient.name.getOrElse("<none>"), c.getOrElse(0))
        )
      }
      osIsUp <- Net.isUp(Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint)
    } yield {
      val s1 = Service(name = "Route", error = !checkRoute1)
      val s2 = Service(name = "OpenSearch", error = !osIsUp)
      HealthServices(
        version = version,
        error = !checkRoute1 || !osIsUp,
        starting = config.httpClient.starting,
        services = List(s1, s2),
        caches
      )
    }
  }
}
