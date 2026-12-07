package com.github.gekomad.httpscope.services

import cats.effect.{IO, Resource}
import com.github.gekomad.smartClient4s.HttpClientProvider
import com.github.gekomad.smartClient4s.model.PropertiesSmartClient4s
import com.github.gekomad.smartClient4s.util.PloggerIO
import com.github.gekomad.smartClient4s.model.FEcontext
import com.github.gekomad.httpscope.HttpScopeServer
import com.github.gekomad.httpscope.cache.CacheProvider
import com.github.gekomad.httpscope.env.Env
import org.http4s.server.Server

import java.time.LocalTime
import scala.concurrent.duration.*
import com.github.gekomad.httpscope.Config
import com.comcast.ip4s.{Hostname, host}
import com.github.gekomad.smartClient4s.cache.caffeine.CaffeineScheduler

object Services {
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)
  private given Option[FEcontext]        = None
  def startServices(
    cacheBundleLogChildIndexDefaultTTL: FiniteDuration,
    cacheBundleLogChildIndexMaximumSize: Option[Long],
    cacheClearScheduler: Option[CaffeineScheduler | LocalTime],
    shutdownTimeout: Duration = Duration.Inf
  )(implicit
    propertiesSmartClient4s: PropertiesSmartClient4s
  ): Resource[IO, (Server, Config)] =
    for {
      caches <- CacheProvider
        .CacheBundleLogChildIndex(
          Some(cacheBundleLogChildIndexDefaultTTL),
          cacheBundleLogChildIndexMaximumSize,
          cacheClearScheduler
        )
        .onFinalize(logger.info("Drop CacheBundle"))

      httpClients <- Resource
        .make(HttpClientProvider.httpClientsResource(proxy = None, name = Some("httpClientNoProxy")))(_ => IO(()))
        .onFinalize(logger.info("Drop httpClientsResource"))
      config = Config(httpClients, caches)
      server <- HttpScopeServer
        .serverResource(
          host"0.0.0.0",
          Env.env.propertiesConfig.httpPort,
          config,
          shutdownTimeout
        )
        .onFinalize(logger.info("Drop server.Server"))
    } yield (server, config)

}
