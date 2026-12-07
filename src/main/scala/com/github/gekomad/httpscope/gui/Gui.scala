package com.github.gekomad.httpscope.gui

import cats.effect.IO
import com.github.gekomad.ittocsv.parser.IttoCSVFormat
import com.github.gekomad.smartClient4s.model.FEcontext
import com.github.gekomad.smartClient4s.util.PloggerIO
import io.circe.Json
import io.circe.generic.auto.*
import io.circe.syntax.*
import com.github.gekomad.httpscope.Config
import com.github.gekomad.httpscope.gui.Model.{Data, DataTable}
import com.github.gekomad.httpscope.nosql.Nosql
import com.github.gekomad.httpscope.nosql.Nosql.apiReportQuery

import java.time.LocalDateTime
import java.util.UUID
import com.github.gekomad.httpscope.tmpFolder

object Gui {
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)
  private given Option[FEcontext]        = None

  private def keywordNonEmpty(keyword: Option[String]): Boolean = keyword.exists(_.length > 3)

  def toCSV(
    domain: String,
    k1: Option[String],
    k2: Option[String],
    error: Boolean,
    acUser: Option[String],
    dateFrom: Option[LocalDateTime],
    dateTo: Option[LocalDateTime]
  )(implicit config: Config): IO[String] = {
    import com.github.gekomad.ittocsv.core.Header.csvHeader
    import com.github.gekomad.ittocsv.parser.io.ToFile.csvToFile
    given IttoCSVFormat =
      com.github.gekomad.ittocsv.parser.IttoCSVFormat.tab.withPrintHeader(true).withRecordSeparator("\n")

    case class DataCsv(
      id: String,
      modifyDate: String,
      idParent: Option[String],
      direction: String,
      error: Boolean,
      responseStatus: Int,
      domain: String,
      url: Option[String],
      user: Option[String],
      api: Option[String],
      request: Option[String],
      response: Option[String]
    )
    object DataCsv {
      def apply(d: Data)(implicit config: Config): IO[DataCsv] = for {
        request  <- d.idRequest.fold(IO(None))(a => getRequestJson(UUID.fromString(a)).map(Some(_)))
        response <- d.idResponse.fold(IO(None))(a => getResponseJson(UUID.fromString(a)).map(Some(_)))
      } yield DataCsv(
        d.id,
        d.modifyDate,
        d.idParent,
        d.direction,
        d.error,
        d.responseStatus,
        d.domain,
        d.url,
        d.user,
        d.api,
        request,
        response
      )
    }
    val a1 = getPaginated1(
      0,
      10000,
      domain,
      k1,
      k2,
      error,
      acUser,
      dateFrom,
      dateTo
    )

    logger.info(s"toCSV start   $domain $k1 $k2 $error") *> a1.flatMap { list2 =>
      list2._2.map(a => DataCsv(a)).sequence.flatMap { list1 =>
        val tuple            = list1.map(a => Tuple.fromProductTyped(a))
        val fileName         = s"httpscope_${UUID.randomUUID.toString}.csv"
        val filePath: String = s"$tmpFolder/$fileName"
        csvToFile(tuple, filePath, Some(csvHeader[DataCsv])) *> IO(fileName)
      }
    }
  }

  def getPaginated(
    start: Int,
    length: Int,
    domain: String,
    k1: Option[String],
    k2: Option[String],
    error: Boolean,
    acUser: Option[String],
    dateFrom: Option[LocalDateTime],
    dateTo: Option[LocalDateTime]
  )(implicit config: Config): IO[Json] = {
    val a1 = getPaginated1(
      start,
      length,
      domain,
      k1,
      k2,
      error,
      acUser,
      dateFrom,
      dateTo
    )
    logger.info(s"getPaginated start $start $length $domain $k1 $k2 $error") *> a1.map { a =>
      DataTable(a._1, a._1, 0, a._2).asJson
    }
  }

  def apiReport(
    dateFrom: Option[LocalDateTime],
    dateTo: Option[LocalDateTime]
  )(implicit config: Config): IO[String] = {
    import com.github.gekomad.ittocsv.core.ToCsv.toCsvL
    given IttoCSVFormat = IttoCSVFormat.default
    apiReportQuery(dateFrom, dateTo).map { a => toCsvL(a) }
  }

  private def getPaginated1(
    start: Int,
    length: Int,
    domain: String,
    k1: Option[String],
    k2: Option[String],
    error: Boolean,
    acUser: Option[String],
    dateFrom: Option[LocalDateTime],
    dateTo: Option[LocalDateTime]
  )(implicit config: Config): IO[(Int, List[Data])] = {

    val keyword11 = k1.map(_.replace(",", ""))
    val keyword22 = k2.map(_.replace(",", ""))
    val a1 =
      (domain, keyword11, keyword22) match {
        // no keyword / no domain
        case (domain, keyword11, keyword22) if keyword11.isEmpty && keyword22.isEmpty && domain == "all" =>
          Nosql.query(start, length, None, None, None, error, acUser, dateFrom, dateTo)
        // no domain / keyword
        case (domain, keyword11, keyword22)
            if domain == "all" && (keywordNonEmpty(keyword11) || keywordNonEmpty(keyword22)) =>
          Nosql.query(
            start,
            length,
            firstKeyword = keyword11,
            secondKeyword = keyword22,
            domain1 = None,
            error,
            acUser,
            dateFrom,
            dateTo
          )

        // domain / no keyword
        case (domain, keyword11, _) if keyword11.isEmpty && domain != "all" =>
          Nosql.query(
            start,
            length,
            firstKeyword = None,
            secondKeyword = None,
            domain1 = Some(domain),
            error,
            acUser,
            dateFrom,
            dateTo
          )

        // domain / keyword
        case (domain, keyword11, keyword22) if keywordNonEmpty(keyword11) && domain != "all" =>
          Nosql.query(
            start,
            length,
            firstKeyword = keyword11,
            secondKeyword = keyword22,
            domain1 = Some(domain),
            error,
            acUser,
            dateFrom,
            dateTo
          )
        case _ => IO(0, List.empty[Data])
      }
    a1
  }

  def getRequestJson(id: UUID)(implicit config: Config): IO[String] = Queries.getRequestJson(id)

  def getResponseJson(id: UUID)(implicit config: Config): IO[String] = Queries.getResponseJson(id)

  def getDomains(implicit config: Config): IO[List[(String, String)]] = Queries.getDomains
}
