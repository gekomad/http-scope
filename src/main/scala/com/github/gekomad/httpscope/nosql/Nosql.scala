package com.github.gekomad.httpscope.nosql

import cats.effect.IO
import com.github.gekomad.smartClient4s.HttpHeader.applicationNdJson
import com.github.gekomad.smartClient4s.model.UriAndOpt
import com.github.gekomad.smartClient4s.util.{PloggerIO, Retry}
import com.github.gekomad.smartClient4s.model.FEcontext
import io.circe.generic.auto.*
import io.circe.syntax.*
import io.circe.{HCursor, Json}
import com.github.gekomad.httpscope
import com.github.gekomad.httpscope.Config
import com.github.gekomad.httpscope.dao.DaoLogger
import com.github.gekomad.httpscope.env.{Env, OpenSearchEnv}
import com.github.gekomad.httpscope.gui.Model.{Data, Log}
import com.github.gekomad.smartClient4s.model.{HttpCall, LogDirection}
import org.http4s.*
import org.http4s.dsl.io.*
import java.time.{LocalDateTime, ZoneId}
import java.util.UUID
import scala.concurrent.duration.DurationInt
import com.github.gekomad.smartClient4s.util.DecoderCirce.given

case class hits(
  _source: _source
)

private case class Children(
  session: Option[String],
  id: UUID,
  direction: LogDirection,
  modify_date: LocalDateTime,
  error: Boolean,
  status: Int,
  domain: String,
  endpoint: Option[String],
  method: String,
  user: Option[String],
  api: Option[String],
  line: Option[Json],
  has_request_payload: Boolean,
  has_response_payload: Boolean,
  info: Option[String],
  fromCache: Option[Boolean],
  timeMills: Option[Int]
)

private case class _source(
  session: Option[String],
  id: UUID,
  direction: LogDirection,
  modify_date: LocalDateTime,
  error: Boolean,
  status: Int,
  domain: String,
  endpoint: Option[String],
  method: String,
  children: List[Children],
  user: Option[String],
  api: Option[String],
  line: Option[Json],
  has_request_payload: Boolean,
  has_response_payload: Boolean,
  info: Option[String],
  fromCache: Option[Boolean],
  timeMills: Option[Int]
)

object Nosql {
  private given Option[FEcontext]        = None
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)
  given Retry                            = Retry(2, 1.second)

  import io.circe.parser.parse

  private def createOpenSearchBulk(
    entityParent: HttpCall,
    childrenList: List[HttpCall]
  )(implicit config: Config): IO[Json] = {
    case class RootInterface(
      session: Option[String],
      domains: List[String],
      ids: List[String],
      id: UUID,
      direction: LogDirection,
      modify_date: LocalDateTime,
      error: Boolean,
      status: Option[Status],
      domain: String,
      endpoint: Option[String],
      method: String,
      children: List[Children],
      user: Option[String],
      api: Option[String],
      line: Option[Json],
      has_request_payload: Boolean,
      has_response_payload: Boolean,
      info: Option[String],
      fromCache: Option[Boolean],
      timeMills: Option[Int]
    )
    val domains: List[String] = {
      val domainsParent = List(entityParent.api.getOrElse(""), entityParent.domain)
      val domainsChildren = childrenList
        .map(c => if (c.domain == "eoi" && c.url.exists(_.contains("/misc/invalidate"))) "" else c.domain)
        .filter(_.nonEmpty)
      (domainsChildren ::: domainsParent).distinct
    }

    val ids: IO[List[String]] = {

      val idsParent = DaoLogger.readIndexed(entityParent.id).map { a => entityParent.id.toString :: a }
      for {
        b <- idsParent
      } yield (childrenList.map(_.id.toString) ::: b).distinct
    }

    val children: List[Children] = {
      childrenList
        .map { entity =>
          Children(
            session = entity.session,
            id = entity.id,
            direction = entity.direction,
            modify_date = entity.modifyDate,
            error = entity.error,
            status = entity.responseStatus.fold(Ok.code)(_.code),
            domain = entity.domain,
            endpoint = entity.url,
            method = entity.method,
            user = entity.user,
            api = entity.api,
            line = entity.line.map(_.asJson),
            has_request_payload = entity.requestPayload.isDefined,
            has_response_payload = entity.responsePayload.isDefined,
            info = entity.info,
            fromCache = entity.fromCache,
            timeMills = entity.timeMills
          )
        }
    }

    val res = for {
      i <- ids
    } yield RootInterface(
      session = entityParent.session,
      domains = domains,
      ids = i,
      id = entityParent.id,
      direction = entityParent.direction,
      modify_date = entityParent.modifyDate,
      error = entityParent.error,
      status = entityParent.responseStatus,
      domain = entityParent.domain,
      endpoint = entityParent.url,
      method = entityParent.method,
      children = children,
      user = entityParent.user,
      api = entityParent.api,
      line = entityParent.line.map(_.asJson),
      has_request_payload = entityParent.requestPayload.isDefined,
      has_response_payload = entityParent.responsePayload.isDefined,
      info = entityParent.info,
      fromCache = entityParent.fromCache,
      timeMills = entityParent.timeMills
    )
    res.map(_.asJson)

  }

  private val dateFormat = "yyyy-MM-dd HH:mm:ss"

  private def esInsert(id: UUID, payload: Json)(implicit config: Config): IO[(Json, Status)] = {

    val uri =
      UriAndOpt(
        Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint
          .withPath(
            Uri.Path.unsafeFromString(s"${Env.env.propertiesConfig.openSearchEnv.openSearchIndex}/_doc/$id")
          )
      )
        .copy(headerFields = Some(List(applicationNdJson)))

    val s: IO[(Json, Status, Boolean)] =
      logger.debug(s"insert $id $payload") *> config.httpClient.call[Json, Json](uri, PUT, Some(payload))
    logger.debug(s"esInsert id: $id") *> s.map(a => (a._1, a._2))
  }

  def insertParent(parentCall: HttpCall)(implicit config: Config): IO[(Json, Status)] =
    DaoLogger.readChildren(config.caches.logChildrenCache, parentCall.id).flatMap { children =>
      for {
        ins <- createOpenSearchBulk(parentCall, children.sortBy(_.modifyDate)).flatMap { payloadS =>
          val a: IO[(Json, Status)] = esInsert(parentCall.id, payloadS)
          a
        }
      } yield ins
    }

  def delete(id: UUID, openSearchEnv: OpenSearchEnv)(implicit config: Config): IO[(Json, Status)] = {
    val url = UriAndOpt(
      Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint
        .withPath(Uri.Path.unsafeFromString(s"${openSearchEnv.openSearchIndex}/_doc/$id"))
    )
    config.httpClient.call[Unit, Json](url, DELETE).map(a => (a._1, a._2))
  }

  def existsParent(id: UUID)(implicit config: Config): IO[Boolean] = {
    val uri = UriAndOpt(
      Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint.withPath(
        Uri.Path.unsafeFromString(
          s"/${Env.env.propertiesConfig.openSearchEnv.openSearchIndex}/_doc/$id"
        )
      )
    )
    config.httpClient.call[Unit, Unit](uri, HEAD).map(_._2 == Ok)
  }

  def apiReportQuery(dateFrom: Option[LocalDateTime], dateTo: Option[LocalDateTime])(implicit
    config: Config
  ): IO[List[ApiReportData]] = {
    val bounds = List(
      dateFrom.map(from => "gte" -> Json.fromString(from.format(Data.formatter))),
      dateTo.map(to => "lte" -> Json.fromString(to.format(Data.formatter)))
    ).flatten
    val dateFilter = Option
      .when(bounds.nonEmpty) {
        val range = Json.obj((bounds :+ ("format" -> Json.fromString("yyyy-MM-dd HH:mm:ss")))*)
        val query = Json.obj("range" -> Json.obj("modify_date" -> range))
        s""""query": ${query.noSpaces},"""
      }
      .getOrElse("")

    val j = s"""{
       |  $dateFilter
       |  "size": 0,
       |  "aggs": {
       |    "per_api": {
       |      "terms": {
       |        "field": "api",
       |        "size": 100001111
       |      },
       |      "aggs": {
       |        "totali": {
       |          "value_count": {
       |            "field": "api"
       |          }
       |        },
       |        "con_errori": {
       |          "filter": {
       |            "term": { "error": true }
       |          }
       |        },
       |        "percentuale_errori": {
       |          "bucket_script": {
       |            "buckets_path": {
       |              "errori": "con_errori._count",
       |              "totali": "totali"
       |            },
       |            "script": "params.errori > 0 ? params.errori * 100.0 / params.totali : 0"
       |          }
       |        }
       |      }
       |    }
       |  }
       |}""".stripMargin
    val url = UriAndOpt(
      Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint.withPath(
        Uri.Path.unsafeFromString(
          s"/${Env.env.propertiesConfig.openSearchEnv.openSearchIndex}/_search"
        )
      )
    )

    val json = parse(j).getOrElse(throw new NotImplementedError)
    logger.info(s"es search: $url $j") *> fetchApiReport(url, json)
  }
  def query(
    from: Int,
    size: Int,
    firstKeyword: Option[String],
    secondKeyword: Option[String],
    domain1: Option[String],
    error1: Boolean,
    acUser: Option[String],
    dateFrom: Option[LocalDateTime],
    dateTo: Option[LocalDateTime]
  )(implicit config: Config): IO[(Int, List[Data])] = {

    val url = UriAndOpt(
      Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint.withPath(
        Uri.Path.unsafeFromString(
          s"/${Env.env.propertiesConfig.openSearchEnv.openSearchIndex}/_search?sort=modify_date:desc&size=$size&from=$from"
        )
      )
    )

    val key11                       = firstKeyword.map(_.replaceAll("[^A-Za-z0-9-]", "")).map(_.toLowerCase)
    val key2                        = secondKeyword.map(_.replaceAll("[^A-Za-z0-9-]", "")).map(_.toLowerCase)
    val acUserQuery: Option[String] = acUser.fold(None)(u => Some(s"""{ "term":{ "ids":{ "value": "$u" } } }"""))
    val keywords1                   = List(key11, key2).flatten.map(k => s"""  {"term": { "ids": "$k" } }  """)
    val keywords2                   = if (keywords1.isEmpty) None else Some(keywords1.mkString(","))
    val dateRange = (dateFrom, dateTo) match {
      case (Some(from), Some(to)) =>
        Some(s"""
          |{      "range": {
          |               "modify_date": {
          |                   "gte": "${from.format(Data.formatter)}",
          |                   "lte": "${to.format(Data.formatter)}",
          |                   "format": "$dateFormat"
          |               }
          |           }
          |  }""".stripMargin)
      case (Some(from), None) =>
        Some(s"""
           |{      "range": {
           |               "modify_date": {
           |                   "gte": "${from.format(Data.formatter)}",                               
           |                   "format": "$dateFormat"
           |               }
           |           }
           |  }""".stripMargin)
      case (None, Some(to)) =>
        Some(s"""
           |{      "range": {
           |               "modify_date": { 
           |                   "lte": "${to.format(Data.formatter)}",
           |                   "format": "$dateFormat"
           |               }
           |           }
           |  }""".stripMargin)
      case _ => None
    }

    val j = (keywords2, domain1, error1) match {
      case (Some(terms), Some(domain), error) if error =>
        s"""{
           |  "query": {
           |    "bool": {
           |      "must": [
           |        {
           |          "term": {
           |            "error": {
           |              "value": true
           |            }
           |          }
           |        },
           |         $terms,
           |        {
           |          "term": {
           |            "domains": {
           |              "value": "$domain"
           |            }
           |          }
           |        }${acUserQuery.fold("")(a => s",$a")}
           |        ${dateRange.fold("")(a => s",$a")}
           |      ]
           |    }
           |  }
           |}
           |""".stripMargin
      case (Some(terms), Some(domain), error) if !error =>
        //        esUri.withPath(s"/$esIndex/_search?q=$key+AND+domain:$domain&sort=modify_date:desc&size=$size&from=$from")
        s"""{
           |  "query": {
           |    "bool": {
           |      "must": [
           |        $terms,
           |        {
           |          "term": {
           |            "domains": {
           |              "value": "$domain"
           |            }
           |          }
           |        }${acUserQuery.fold("")(a => s",$a")}
           |         ${dateRange.fold("")(a => s",$a")}
           |      ]
           |    }
           |  }
           |}
           |""".stripMargin
      case (Some(terms), None, error) if !error =>
        //        esUri.withPath(s"/$esIndex/_search?q=$key&sort=modify_date:desc&size=$size&from=$from")
        s"""{
           |  "query": {
           |    "bool": {
           |      "must": [
           |        $terms ${acUserQuery.fold("")(a => s",$a")}
           |        ${dateRange.fold("")(a => s",$a")}
           |      ]
           |    }
           |  }
           |}
           |""".stripMargin
      case (Some(terms), None, error) if error =>
        //        esUri.withPath(s"/$esIndex/_search?q=$key+AND+error:true&sort=modify_date:desc&size=$size&from=$from")
        s"""{
           |  "query": {
           |    "bool": {
           |      "must": [
  {
           |          "term": {
           |            "error": {
           |              "value": true
           |            }
           |          }
           |        },
           |        $terms
           |        ${acUserQuery.fold("")(a => s",$a")}
           |          ${dateRange.fold("")(a => s",$a")}
           |      ]
           |    }
           |  }
           |}
           |""".stripMargin
      case (None, Some(domain), error) if error =>
        //        esUri.withPath(s"/$esIndex/_search?q=domain:$domain+AND+error:true&sort=modify_date:desc&size=$size&from=$from")
        s"""{
           |  "query": {
           |    "bool": {
           |      "must": [
           |        {
           |          "term": {
           |            "error": {
           |              "value": true
           |            }
           |          }
           |        },
           |        {
           |          "term": {
           |            "domains": {
           |              "value": "$domain"
           |            }
           |          }
           |        } ${acUserQuery.fold("")(a => s",$a")}
           |          ${dateRange.fold("")(a => s",$a")}
           |      ]
           |    }
           |  }
           |}
           |""".stripMargin
      case (None, Some(domain), error) if !error =>
        //        esUri.withPath(s"/$esIndex/_search?q=domain:$domain&sort=modify_date:desc&size=$size&from=$from")
        s"""{
           |  "query": {
           |    "bool": {
           |      "must": [
           |        {
           |          "term": {
           |            "domains": {
           |              "value": "$domain"
           |            }
           |          }
           |        } ${acUserQuery.fold("")(a => s",$a")}
           |         ${dateRange.fold("")(a => s",$a")}
           |      ]
           |    }
           |  }
           |}
           |""".stripMargin

      case (None, None, error) if !error =>
        if (acUserQuery.isEmpty && dateRange.isEmpty) "{}"
        else
          s"""{
               |   "query":{
               |      "bool":{
               |         "must":[
               |            ${acUserQuery.fold("")(identity)}
               |            ${dateRange.fold("")(a => if (acUserQuery.isDefined) s",$a" else a)}
               |         ]
               |      }
               |   }
               |}""".stripMargin

      case (None, None, error) if error =>
        s"""{
           |  "query": {
           |    "bool": {
           |      "must": [
           |        {
           |          "term": {
           |            "error": {
           |              "value": true
           |            }
           |          }
           |        }  ${acUserQuery.fold("")(a => s",$a")}
           |        ${dateRange.fold("")(a => s",$a")}
           |      ]
           |    }
           |  }
           |}
           |""".stripMargin
      case _ => throw new NotImplementedError
    }

    val json = parse(j).getOrElse(throw new NotImplementedError)
    logger.info(s"es search: $url $j") *> fetch(url, json)
  }

  private def utcZoned(utcDateTime: LocalDateTime): String = {
    val utcZoned   = utcDateTime.atZone(ZoneId.of("UTC"))
    val localZoned = utcZoned.withZoneSameInstant(ZoneId.systemDefault)
    localZoned.format(Data.formatter)
  }

  def fetch(url: UriAndOpt, json: Json)(implicit config: Config): IO[(Int, List[Data])] = {
    config.httpClient
      .call[Json, Json](url, GET, Some(json))
      .map { json =>
        val cursor: HCursor = json._1.hcursor
        val tot             = cursor.downField("hits").downField("total").downField("value").as[Int].getOrElse(-1)

        val x1 = cursor.downField("hits").downField("hits")

        val httpCallList = x1
          .as[List[hits]]
          .map { a =>
            a.flatMap { p =>
              val s1 = p._source
              val a = Data(
                log = Log(),
                id = s1.id.toString,
                modifyDate = utcZoned(s1.modify_date),
                idParent = None,
                direction = LogDirection.in.toString,
                error = s1.error,
                responseStatus = s1.status,
                domain = s1.domain,
                url = s1.endpoint.map(url => s"(${s1.method}) $url"),
                user = s1.user,
                api = s1.api,
                line = s1.line.map(_.spaces2),
                idRequest = if (s1.has_request_payload) Some(s1.id.toString) else None,
                idResponse = if (s1.has_response_payload) Some(s1.id.toString) else None,
                info1 = s1.info,
                session = s1.session,
                fromCache = s1.fromCache,
                timeMills = s1.timeMills
              )

              val b = s1.children.map(s =>
                Data(
                  log = Log(),
                  id = s.id.toString,
                  modifyDate = utcZoned(s.modify_date),
                  idParent = Some(s1.id.toString),
                  direction =
                    if (s.endpoint.isEmpty) LogDirection.info.toString
                    else if (s.direction == LogDirection.out && s.method == "GET" /*&& !s1.has_response_payload*/ )
                      LogDirection.inout.toString
                    else s.direction.direction,
                  error = s.error,
                  responseStatus = s.status,
                  domain = s.domain,
                  url = s.endpoint.map(url => s"(${s.method}) $url"),
                  user = s.user,
                  api = s.api,
                  line = s.line.map(_.spaces2),
                  idRequest = if (s.has_request_payload) Some(s.id.toString) else None,
                  idResponse = if (s.has_response_payload) Some(s.id.toString) else None,
                  info1 = s.info,
                  session = s.session,
                  fromCache = s.fromCache,
                  timeMills = s.timeMills
                )
              )
              a :: b.reverse
            }
          }
        val l = httpCallList match {
          case Left(_)      => Nil
          case Right(value) => value
        }
        (tot, l)
      }
  }

  case class ApiReportData(
    Api: String,
    Tot: Long,
    Errors: Long,
    PercentageError: Double
  )
  def fetchApiReport(url: UriAndOpt, json: Json)(implicit config: Config): IO[List[ApiReportData]] = {
    case class AggregationResult(
      key: String,
      doc_count: Long,
      totali: ValueResult,
      con_errori: DocCountResult,
      percentuale_errori: ValueResult
    )

    case class ValueResult(value: Double)

    case class DocCountResult(doc_count: Long)

    val o = config.httpClient
      .call[Json, Json](url, GET, Some(json))
      .map { json =>
        val cursor: HCursor = json._1.hcursor
        val list =
          cursor
            .downField("aggregations")
            .downField("per_api")
            .downField("buckets")
            .as[List[AggregationResult]]
            .getOrElse(Nil)
        list
      }
    o.map {
      _.map { a =>
        ApiReportData(
          Api = a.key,
          Tot = a.doc_count,
          Errors = a.con_errori.doc_count,
          PercentageError = a.percentuale_errori.value
        )
      }
    }
  }

  private def domains(url: UriAndOpt, json: Json)(implicit config: Config): IO[List[(String, String)]] = {
    def decodeFE(domain: String) = {
      val a = domain.replace("_", " ")
      (if (a.contains("library")) s"$a (lib)" else a).capitalize
    }
    config.httpClient.call[Json, Json](url, GET, Some(json)).map { response =>
      val aggregations  = response._1.hcursor.downField("aggregations")
      val parentDomains = aggregations.downField("parent_domains").get[List[(key: String)]]("buckets")
      val childDomains = aggregations
        .downField("children_nested")
        .downField("distinct_domains")
        .get[List[(key: String)]]("buckets")
      val keys = (parentDomains.getOrElse(Nil) ::: childDomains.getOrElse(Nil))
        .map(_.key)
        .filterNot(_ == "all")
        .distinct
        .sorted

      ("all", "all") :: keys.map(domain => (domain, decodeFE(domain)))
    }
  }

  def insertRequestPayload(id: UUID, payload: Option[String])(implicit config: Config): IO[Unit] =
    insertPayload(id, payload, Env.env.propertiesConfig.openSearchEnv.openSearchRequestPayload)

  def fetchRequestPayload(id: UUID)(implicit config: Config): IO[String] =
    fetchPayload(id, Env.env.propertiesConfig.openSearchEnv.openSearchRequestPayload)

  def insertResponsePayload(id: UUID, payload: Option[String])(implicit config: Config): IO[Unit] =
    insertPayload(id, payload, Env.env.propertiesConfig.openSearchEnv.openSearchResponsePayload)

  def fetchResponsePayload(id: UUID)(implicit config: Config): IO[String] =
    fetchPayload(id, Env.env.propertiesConfig.openSearchEnv.openSearchResponsePayload)
  def getDomains(implicit config: Config): IO[List[(String, String)]] = {
    val query = """
              |{
              |  "size": 0,
              |  "aggs": {
              |    "parent_domains": {
              |      "terms": {
              |        "field": "domain",
              |        "size": 10000
              |      }
              |    },
              |    "children_nested": {
              |      "nested": {
              |        "path": "children"
              |      },
              |      "aggs": {
              |        "distinct_domains": {
              |          "terms": {
              |            "field": "children.domain",
              |            "size": 10000
              |          }
              |        }
              |      }
              |    }
              |  }
              |}""".stripMargin
    val url = UriAndOpt(
      Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint.withPath(
        Uri.Path.unsafeFromString(s"/${Env.env.propertiesConfig.openSearchEnv.openSearchIndex}/_search")
      )
    )
    domains(url, parse(query).getOrElse(throw new NotImplementedError))
  }

  private def insertPayload(id: UUID, payload: Option[String], index: String)(implicit config: Config): IO[Unit] = {
    import io.circe.generic.auto.*
    import io.circe.syntax.*
    payload match {
      case Some(value) =>
        case class Pa(modify_date: LocalDateTime, payload: String)
        val url = UriAndOpt(
          Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint
            .withPath(Uri.Path.unsafeFromString(s"/$index/_create/$id"))
        )
          .copy(headerFields = Some(List(applicationNdJson)))
        val q = Pa(modify_date = LocalDateTime.now(), payload = value).asJson.spaces2
        config.httpClient.call[String, Unit](url, POST, Some(q)).as(())
      case None => IO(())
    }
  }

  private def fetchPayload(id: UUID, index: String)(implicit config: Config): IO[String] = {
    val url = UriAndOpt(
      Env.env.propertiesConfig.openSearchEnv.openSearchEndpoint.withPath(Uri.Path.unsafeFromString(s"/$index/_doc/$id"))
    )

    config.httpClient
      .call[Unit, Json](url, GET)
      .map { json =>
        val cursor: HCursor = json._1.hcursor
        val payload         = cursor.downField("_source").downField("payload").as[String].getOrElse("")
        payload
      }

  }
}
