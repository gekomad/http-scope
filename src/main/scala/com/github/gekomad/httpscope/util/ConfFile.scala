package com.github.gekomad.httpscope.util

import com.comcast.ip4s.Port
import com.github.gekomad.httpscope.util.Misc.exit
import com.github.gekomad.smartClient4s.cache.caffeine.CaffeineScheduler
import com.github.gekomad.smartClient4s.cache.caffeine.CaffeineScheduler.ClearScheduler
import org.http4s.Uri

import java.time.LocalTime
import java.util.concurrent.TimeUnit
import scala.concurrent.duration.FiniteDuration
import scala.io.Source
import scala.util.{Failure, Success, Try, Using}

case class ConfFile(fileNAme: String) {

  private val keyValue: Map[String, String] = Using.resource(Source.fromFile(fileNAme)) { source =>
    source.getLines().zipWithIndex.foldLeft(Map.empty[String, String]) { case (entries, (rawLine, index)) =>
      val line = rawLine.trim
      if (line.isEmpty || line.startsWith("#")) entries
      else {
        val separator = line.indexOf('=')
        val location  = s"$fileNAme:${index + 1}"
        if (separator <= 0) error(s"$location: expected key=value")

        val key = line.substring(0, separator).trim
        if (entries.contains(key)) error(s"$location: duplicate key '$key'")

        entries.updated(key, line.substring(separator + 1).trim)
      }
    }
  }

  private def error(err: String): Nothing = exit(s"Fatal error in $err")

  private def error(field: String, err: String): Nothing = exit(s"Fatal error in $fileNAme field: '$field' - $err")

  def getStringOption(name: String): Option[String] = keyValue.get(name)
  def getString(name: String): String               = getStringOption(name).getOrElse(error(name, "not found"))
  def getBoolean(name: String): Boolean =
    getString(name).toBooleanOption.getOrElse(error(name, "is not a valid Boolean"))

  def getLongOption(name: String): Option[Long] =
    getStringOption(name).map(_.toLongOption.getOrElse(error(name, "is not a Long")))
  def getIntOption(name: String): Option[Int] =
    getStringOption(name).map(_.toIntOption.getOrElse(error(name, "is not a Int")))
  def getLocalTimeOption(name: String): Option[LocalTime] = getStringOption(name).map { a =>
    val b    = a.split(",")
    val hour = b(0).trim.toIntOption.getOrElse(error(name, s"first value in $a is not a valid hour"))
    if (hour < 0 || hour > 23) error(name, s"first value in $a ($hour) is not a valid hour (valid values 0 - 23)")
    val minute = b(1).trim.toIntOption.getOrElse(error(name, s"second value in $a is not a valid minute"))
    if (minute < 0 || minute > 59)
      error(name, s"second value in $a ($minute) is not a valid minute (valid values 0 - 59)")
  LocalTime.of(hour, minute)
  }
  def getInt(name: String): Int = getIntOption(name).getOrElse(error(name, "is not a Number"))

  def getPort(name: String): Port = Port.fromInt(getInt(name)).getOrElse(error(name, "is not a valid Port"))

  def getUri(name: String): Uri = getUriOption(name).getOrElse(error(name, "is not a valid Uri"))
  def getClearSchedulerOption(name: String): Option[CaffeineScheduler | java.time.LocalTime] =
    getStringOption(name).flatMap { value =>
      Try(LocalTime.parse(value)) match {
        case Success(value) => Some(value)
        case Failure(_) =>
          if (value.toLowerCase.replace("\"", "").replace("'", "") == "systemscheduler") Some(ClearScheduler)
          else error(name, s"$value is not a valid ClearSchedule  (valid values either hh:mm:ss or 'systemScheduler')")
      }

    }
  def getUriOption(name: String): Option[Uri] = getStringOption(name).flatMap { value =>
    val normalized = if (value.contains("://")) value else s"http://$value"
    Uri.fromString(normalized).toOption
  }

  def getSeconds(name: String): FiniteDuration = FiniteDuration.apply(getInt(name), TimeUnit.SECONDS)
  def getMillsOption(name: String): Option[FiniteDuration] =
    getIntOption(name).map(a => FiniteDuration.apply(a, TimeUnit.MILLISECONDS))
  def getTuple2(name: String): (String, String) = {
    val a    = getString(name)
    val b    = a.split(":")
    val user = b(0).trim
    val pass = b(1).trim
    (user, pass)
  }

}
