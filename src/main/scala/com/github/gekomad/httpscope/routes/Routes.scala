package com.github.gekomad.httpscope.routes

import cats.effect.*
import com.github.gekomad.smartClient4s.util.{PloggerIO, Retry}
import com.github.gekomad.smartClient4s.model.FEcontext
import io.circe.generic.auto
import io.circe.generic.auto.*
import com.github.gekomad.httpscope.{Config, Error_, tmpFolder}
import com.github.gekomad.httpscope.dao.DaoLogger
import com.github.gekomad.httpscope.env.Env
import com.github.gekomad.httpscope.gui.Gui
import com.github.gekomad.httpscope.gui.Gui.{getDomains, getPaginated, getRequestJson, getResponseJson, toCSV}
import com.github.gekomad.httpscope.nosql.{ExtractOpensearch, Nosql}
import com.github.gekomad.httpscope.services.{CheckHealth, Index}
import com.github.gekomad.httpscope.util.StringUtil.toOption
import com.github.gekomad.httpscope.util.BasicAuthentication
import com.github.gekomad.httpscope.util.Misc.deleteFile
import org.http4s.*
import org.http4s.circe.*
import org.http4s.circe.CirceEntityEncoder.circeEntityEncoder
import org.http4s.dsl.Http4sDsl
import org.http4s.dsl.io.*
import org.http4s.headers.{`Content-Disposition`, `Content-Type`}
import org.http4s.headers.Location
import org.http4s.server.Router
import org.typelevel.ci.CIString
import org.typelevel.log4cats.slf4j.Slf4jFactory
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import scala.concurrent.duration.*
import scala.util.{Failure, Success, Try}

object Routes {
  private given Option[FEcontext]        = None
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)

  given Slf4jFactory[IO] = Slf4jFactory.create[IO]

  type BasicAuthUser = String

  val credentialsAdmin: Map[BasicAuthUser, BasicAuthUser] = Map(Env.env.propertiesConfig.credentialsAdmin)
  private val credentialsSync = Map(Env.env.propertiesConfig.credentials) ++ credentialsAdmin

  private val credentialsGui = Map(Env.env.propertiesConfig.credentialsGui) ++ credentialsAdmin

  private def finalize(ss: Option[Error_]): IO[Response[IO]] =
    ss.fold(Ok())(e => InternalServerError(e))

  private def syncRoutes(implicit config: Config): AuthedRoutes[BasicAuthUser, IO] = {
    AuthedRoutes.of {
      case POST -> Root / "index" / idParent / word as _ =>
        val a =
          Try(UUID.fromString(idParent)).toOption match {
            case None        => BadRequest(s"$idParent is not a valid UUID")
            case Some(value) => DaoLogger.index(value, word) *> Ok()
          }
        logger.info(s"route index $idParent $word") *> a
      case req @ POST -> Root / "child" as _ =>
        logger.info("route index child") *> Index.indexSync(req.req).flatMap(finalize)

      case req @ POST -> Root / "parent" as _ =>
        logger.info("route index parent") *> Index.indexSync(req.req).flatMap(finalize)
    }
  }

  private def waitForShutdown: IO[Unit] = IO.sleep(2.seconds)

  private def guiRoutes(implicit config: Config): AuthedRoutes[BasicAuthUser, IO] = {
    val formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    val resourcesPath = {
      val a = "resources/gui"
      import java.nio.file.{Files, Path}
      val path = Path.of(a)
      if (Files.exists(path)) path
      else {
        val path = java.nio.file.Paths.get(".").toAbsolutePath
        s"$path/src/main/resources/gui"
      }
    }
    AuthedRoutes.of {
      case req @ GET -> Root / "gui" / "get_data" / u as _ =>
        val domain = req.req.params("domain").trim
        val error  = req.req.params("error").toBoolean
        val length = req.req.params("length").toInt
        val start  = req.req.params("start").toInt
        val dateFrom =
          req.req
            .params("date_from")
            .toOption
            .flatMap(a => Try(LocalDateTime.parse(a, formatter).minusHours(1)).toOption)
        val dateTo =
          req.req.params("date_to").toOption.flatMap(a => Try(LocalDateTime.parse(a, formatter).minusHours(1)).toOption)
        val acUser        = req.req.params("ac_user").toOption.map(_.toLowerCase.slice(0, 50))
        val keyword       = req.req.params("search[value]").toOption.map(_.slice(0, 36))
        val secondKeyword = req.req.params.get("second_keyword").flatMap(_.toOption.map(_.toLowerCase.slice(0, 36)))
        for {
          _ <- logger.info(s"get_data start $u")
          a <- getPaginated(start, length, domain, keyword, secondKeyword, error, acUser, dateFrom, dateTo)
          _ <- logger.info("get_data end")
          r <- Ok(a)
        } yield r
      case req @ GET -> Root / "gui" / "csv" / u as _ =>
        val domain = req.req.params("domain").trim
        val error  = req.req.params("error").toBoolean
        val acUser = req.req.params("ac_user").toOption.map(_.toLowerCase.slice(0, 50))
        val dateFrom =
          req.req
            .params("date_from")
            .toOption
            .flatMap(a => Try(LocalDateTime.parse(a, formatter).minusHours(1)).toOption)
        val dateTo =
          req.req.params("date_to").toOption.flatMap(a => Try(LocalDateTime.parse(a, formatter).minusHours(1)).toOption)

        val keyword       = req.req.params("keyword").toOption.map(_.slice(0, 36))
        val secondKeyword = req.req.params.get("second_keyword").flatMap(_.toOption.map(_.toLowerCase.slice(0, 36)))
        for {
          _       <- logger.info(s"csv start $u")
          csvFile <- toCSV(domain, keyword, secondKeyword, error, acUser, dateFrom, dateTo)
          _       <- logger.info(s"csv end $csvFile")
          r       <- Ok(csvFile)
        } yield r

      case req @ GET -> Root / "gui" / "api_report" / _ as _ =>
        val params = req.req.params
        val dateFrom =
          params.get("date_from").flatMap(a => Try(LocalDateTime.parse(a, formatter).minusHours(1)).toOption)
        val dateTo =
          params.get("date_to").flatMap(a => Try(LocalDateTime.parse(a, formatter).minusHours(1)).toOption)

        Gui.apiReport(dateFrom, dateTo).map { report =>
          Response[IO](Status.Ok)
            .withEntity(report)(using EntityEncoder.stringEncoder)
            .putHeaders(
              `Content-Type`(MediaType.text.csv, Charset.`UTF-8`),
              `Content-Disposition`("attachment", Map(CIString("filename") -> "api_report.csv"))
            )
        }

      case GET -> Root / "get_request_payload" / id as _ =>
        val a = Try(UUID.fromString(id)) match {
          case Failure(_)     => BadRequest(s"$id is not a valid UUID")
          case Success(value) => Ok(getRequestJson(value))
        }
        logger.trace("get_request_payload") *> a

      case GET -> Root / "get_response_payload" / id as _ =>
        logger.trace("get_response_payload") *> {
          Try(UUID.fromString(id)) match {
            case Failure(_)     => BadRequest(s"$id is not a valid UUID")
            case Success(value) => Ok(getResponseJson(value))
          }
        }
      case req @ GET -> Root / "csv" / "download" / path / u as _ =>
        val filePath = s"$tmpFolder/$path"
        logger.trace(s"download csv $path $u") *>
          StaticFile
            .fromPath(fs2.io.file.Path(filePath), Some(req.req))
            .map { response =>
              if (response.status == Status.Ok)
                response.withBodyStream(response.body.onFinalize(deleteFile(filePath)))
              else response
            }
            .getOrElseF(NotFound())
      case req @ GET -> Root / "img" / path / u as _ =>
        logger.trace(s"img $u") *>
          StaticFile.fromPath(fs2.io.file.Path(s"$resourcesPath/img/$path"), Some(req.req)).getOrElseF(NotFound())
      case req @ GET -> Root / directory / fileName as _
          if (directory == "js" || directory == "css") && fileName.matches(
            s"[A-Za-z0-9][A-Za-z0-9._-]*[.]$directory"
          ) =>
        StaticFile
          .fromPath(fs2.io.file.Path(s"$resourcesPath/$directory/$fileName"), Some(req.req))
          .getOrElseF(NotFound())
      case req @ GET -> Root / "css" / directory / fileName as _
          if (directory == "fonts" || directory == "images") && fileName.matches(
            "[A-Za-z0-9][A-Za-z0-9._-]*[.](woff2?|png)"
          ) =>
        StaticFile
          .fromPath(fs2.io.file.Path(s"$resourcesPath/css/$directory/$fileName"), Some(req.req))
          .getOrElseF(NotFound())
      case req @ GET -> Root / u as _ =>
        logger.trace(s"/ $u") *>
          StaticFile.fromPath(fs2.io.file.Path(s"$resourcesPath/index.html"), Some(req.req)).getOrElseF(NotFound())

      case GET -> Root / "getDomains" / u as _ =>
        logger.info(s"route getDomains $u") *> getDomains.flatMap(a => Ok(a))
    }
  }

  private def adminRoutes(implicit config: Config): AuthedRoutes[BasicAuthUser, IO] = {
    AuthedRoutes.of {
      case DELETE -> Root / id as _ =>
        logger.trace(s"delete $id") *> {
          Try(UUID.fromString(id)) match {
            case Success(value) =>
              Nosql.delete(value, Env.env.propertiesConfig.openSearchEnv).handleErrorWith(_ => IO.unit) *>
                Ok()
            case _ => logger.error("not uuid") *> BadRequest("not uuid")
          }
        }

      case GET -> Root / "ping" / ping as _ =>
        logger.trace(s"ping $ping") *>
          Ok(s"pong $ping")

      case GET -> Root / "kafka_enable" / value as _ =>
        val v = value.toBoolean

        com.github.gekomad.httpscope.KafkaConsumerSuspend.suspendKafkaConsumer = !v
        logger.info(s"kafka queue enabled: $v ") *>
          Ok(s"kafka queue enabled: $v")

      case POST -> Root / "extract_opensearch" / foo as _ =>
        logger.info(s"extract_opensearch $foo") *> ExtractOpensearch.go(
          Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint,
          Env.env.propertiesConfig.openSearchEnv.openSearchIndex
        ) *> Ok()

      case GET -> Root / "shutdown" / foo as _ =>
        waitForShutdown *> logger.info(s"$foo Now you can shutdown") *> Ok("Now you can shutdown")
    }
  }
  given Retry = Retry(2, 1.second)

  private def cachedRoutes(implicit config: Config): HttpRoutes[IO] = {
    val dsl = new Http4sDsl[IO] {}
    import dsl.*
    HttpRoutes.of[IO] { case GET -> Root / "invalidate" =>
      for {
        _ <- config.httpClient.invalidateCache
        a <- Ok("invalidate")
      } yield a
    }
  }
  private def nonProtectRoutes(implicit config: Config): HttpRoutes[IO] = {

    val dsl = new Http4sDsl[IO] {}
    import dsl.*
    HttpRoutes.of[IO] {

      case req @ GET -> Root =>
        val target = Uri.unsafeFromString("/gui/index.html").copy(query = req.uri.query)
        SeeOther(Location(target))
      case GET -> Root / "check" =>
        for {
          health <- CheckHealth.check
          resp   <- if (health.error) InternalServerError(health) else Ok(health)
        } yield resp

    }
  }

  def serviceRouter(implicit config: Config): HttpRoutes[IO] = {
    Router(
      "/log"    -> BasicAuthentication(credentialsSync).authMiddleware(syncRoutes),
      "/admin"  -> BasicAuthentication(credentialsAdmin).authMiddleware(adminRoutes),
      "/gui"    -> BasicAuthentication(credentialsGui).authMiddleware(guiRoutes),
      "/cached" -> cachedRoutes,
      "/"       -> nonProtectRoutes
    )
  }
}
