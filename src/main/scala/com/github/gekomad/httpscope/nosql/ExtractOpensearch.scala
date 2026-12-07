package com.github.gekomad.httpscope.nosql

import cats.effect.*
import com.github.gekomad.smartClient4s.model.UriAndOpt
import com.github.gekomad.smartClient4s.util.Retry
import fs2.io.file.{Files, Path}
import fs2.{Stream, text}
import io.circe.*
import io.circe.generic.auto.*
import io.circe.syntax.*
import com.github.gekomad.httpscope.Config
import org.http4s.*
import org.http4s.Method.GET
import org.http4s.Status.Ok
import org.typelevel.log4cats.*
import org.typelevel.log4cats.slf4j.Slf4jFactory
import scala.concurrent.duration.DurationInt
import com.github.gekomad.httpscope.tmpFolder

private case class SearchQuery(size: Int, _source: List[String], query: Json)
private case class ScrollRequest(scroll: String, scroll_id: String)
private case class Source(
  session: Option[String],
  id: Option[String],
  user: Option[String],
  modify_date: String
)
private case class Hit(_source: Source)
private case class HitsWrapper(hits: List[Hit])
private case class SearchResponse(_scroll_id: String, hits: HitsWrapper)

object ExtractOpensearch {
  private given LoggerFactory[IO] = Slf4jFactory.create[IO]
  private val logger              = LoggerFactory[IO].getLogger
  private given Retry             = Retry(2, 1.second)

  def go(host: Uri, indexName: String)(implicit config: Config): IO[Unit] = {

    val outputPath = Path(s"$tmpFolder/opensearch_export.csv")

    val pipeline = for {
      _       <- Stream.eval(logger.info(s"Starting fetching data from: $indexName"))
      initial <- Stream.eval(initialSearch(host, indexName))
      hitStream = Stream.unfoldLoopEval(initial) { resp =>
        val hits = resp.hits.hits
        if (hits.isEmpty) IO.pure((Stream.empty, Option.empty[SearchResponse]))
        else makeScrollRequest(host, resp._scroll_id).map(next => (Stream.emits(hits), Some(next)))
      }

      _ <- hitStream
        .flatMap(a => a.map(a => hitToCsvRow(a)))
        .through(text.utf8.encode)
        .through(Files[IO].writeAll(outputPath))
    } yield ()

    pipeline.compile.drain >> logger.info("Export completed")
  }

  private def initialSearch(host: Uri, indexName: String)(implicit config: Config): IO[SearchResponse] = {
    val rangeQuery = Json.obj(
      "range" -> Json.obj(
        "modify_date" -> Json.obj(
          "gte"    -> Json.fromString("now-1d/d"),
          "lt"     -> Json.fromString("now/d"),
          "format" -> Json.fromString("yyyy-MM-dd HH:mm:ss")
        )
      )
    )

    val query = SearchQuery(
      size = 1000,
      _source = List("id", "session", "user", "modify_date"),
      query = rangeQuery
    )
    val uri = host / indexName / "_search" withQueryParam ("scroll", "5m")
    callOpensearch(uri, query.asJson)
  }

  private def makeScrollRequest(host: Uri, scrollId: String)(implicit config: Config): IO[SearchResponse] = {
    val body = ScrollRequest("5m", scrollId)
    callOpensearch(host / "_search" / "scroll", body.asJson)
  }

  private def callOpensearch(uri: Uri, body: Json)(implicit config: Config): IO[SearchResponse] =
    config.httpClient.call[Json, Json](UriAndOpt(uri), GET, Some(body)).map { case (json, st, _) =>
      if (st != Ok) {
        println(json.spaces2)
        ???
      } else json.as[SearchResponse].getOrElse(???)
    }

  private def hitToCsvRow(hit: Hit): String = {
    val s = hit._source

    val row =
      List(s.session, s.id, s.user).map(_.getOrElse("<unknown>").replace(",", ";").replace("\"", "")) :+ s.modify_date

    row.mkString(",") + "\n"
  }
}
