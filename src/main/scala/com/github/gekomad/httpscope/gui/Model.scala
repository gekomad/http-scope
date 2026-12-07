package com.github.gekomad.httpscope.gui

object Model {

  case class Log(
    name: String = "httpscope",
    infoEnabled: Boolean = true,
    debugEnabled: Boolean = true,
    errorEnabled: Boolean = true,
    traceEnabled: Boolean = true,
    warnEnabled: Boolean = true
  )
  object Data {

    import java.time.format.DateTimeFormatter

    val formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

  }

  case class Data(
    log: Log,
    session: Option[String],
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
    line: Option[String],
    info1: Option[String],
    idRequest: Option[String],
    idResponse: Option[String],
    fromCache: Option[Boolean],
    timeMills: Option[Int]
  )
  case class DataTable(recordsTotal: Int, recordsFiltered: Int, draw: Int, data: List[Data])

}
