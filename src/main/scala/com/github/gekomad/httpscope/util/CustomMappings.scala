package com.github.gekomad.httpscope.util

import io.circe.Decoder.Result
import io.circe.{Decoder, Encoder, HCursor, Json}
import com.github.gekomad.httpscope.util.CustomMappings.LocalDateDecodeFormat1
import java.sql.Timestamp
import java.text.SimpleDateFormat
import java.time.{Instant, LocalDateTime, ZoneId}
import java.util.Date
import org.slf4j.{Logger, LoggerFactory}
import scala.util.{Failure, Success, Try}

object localDateDecodeFormat1 extends LocalDateDecodeFormat1 {

  override implicit def decoderFormat: String = "dd/MM/yyyy HH:mm:ss"

  override implicit def encoderFormat: String = "dd/MM/yyyy HH:mm:ss"

  override implicit def zoneId: ZoneId = ZoneId.of("Europe/Rome")
}

object CustomMappings {

  private val log: Logger = LoggerFactory.getLogger(this.getClass)

  given Encoder[Timestamp] & Decoder[Timestamp] = new Encoder[Timestamp]
    with Decoder[Timestamp] {
    override def apply(a: Timestamp): Json = Encoder.encodeLong.apply(a.getTime)

    override def apply(c: HCursor): Result[Timestamp] = Decoder.decodeLong.map(s => new Timestamp(s)).apply(c)
  }

  trait LocalDateDecodeFormat1 {
    implicit def decoderFormat: String
    implicit def encoderFormat: String
    implicit def zoneId: ZoneId

    implicit val DateFormat: Encoder[LocalDateTime] & Decoder[LocalDateTime] = new Encoder[LocalDateTime]
      with Decoder[LocalDateTime] {

      override def apply(localDateTime: LocalDateTime): Json = Encoder.encodeString.apply {
        val date = Date.from(localDateTime.atZone(zoneId).toInstant)

        val simpleDateFormat = new SimpleDateFormat(encoderFormat)
        simpleDateFormat.format(date)
      }

      override def apply(c: HCursor): Result[LocalDateTime] = {
        val a: Decoder[LocalDateTime] = Decoder.decodeString
          .flatMap { s =>
            {
              Try {
                Instant
                  .ofEpochMilli(new SimpleDateFormat(decoderFormat).parse(s).getTime)
                  .atZone(zoneId)
                  .toLocalDateTime
              }
            } match {
              case Failure(exception) =>
                val msg = Option(exception.getMessage).getOrElse(exception.toString)
                log.error(msg)
                Decoder.failedWithMessage(msg)
              case Success(value) =>
                Decoder.const(value)
            }

          }
        a.apply(c)

      }
    }
  }

}
