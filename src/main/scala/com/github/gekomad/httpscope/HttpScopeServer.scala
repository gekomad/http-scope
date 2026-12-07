package com.github.gekomad.httpscope

import cats.effect.{IO, Resource}
import com.comcast.ip4s.*
import com.github.gekomad.httpscope.Config
import com.github.gekomad.httpscope.routes.Routes
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.*
import org.http4s.server.middleware.Logger
import org.http4s.{HttpApp, HttpRoutes, server}
import org.typelevel.log4cats.slf4j.Slf4jFactory
import scala.concurrent.duration.Duration

object HttpScopeServer {

  given Slf4jFactory[IO] = Slf4jFactory.create[IO]

  def serverResource(
    host: Host,
    port: Port,
    config: Config,
    shutdownTimeout: Duration
  ): Resource[IO, server.Server] = {
    val httpApp: HttpRoutes[IO]   = Routes.serviceRouter(using config) // <+>
    val finalHttpApp: HttpApp[IO] = Logger.httpApp(logHeaders = true, logBody = true)(httpApp.orNotFound)
    EmberServerBuilder
      .default[IO]
      .withHost(host)
      .withPort(port)
      .withHttpApp(finalHttpApp)
      .withShutdownTimeout(shutdownTimeout)
      .build
  }
}
