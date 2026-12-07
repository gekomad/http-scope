package com.github.gekomad.httpscope.util

import cats.effect.IO
import cats.implicits.catsSyntaxTuple2Semigroupal
import com.comcast.ip4s.{Host, Port}
import org.http4s.Uri

object Net {

  def isUp(host: Host, port: Port): IO[Boolean] =
    IO.blocking {
      scala.util.Try(new java.net.Socket(host.toString, port.value).close()).isSuccess
    }.handleError(_ => false)

  def isUp(hostUri: Uri): IO[Boolean] =
    (hostUri.host, hostUri.port)
      .mapN { (h, p) =>
        val ip4sHost = Host.fromString(h.toString)
        val ip4sPort = Port.fromInt(p)
        (ip4sHost, ip4sPort).mapN((h, p) => isUp(h, p))
      }
      .flatten
      .fold(IO(false))(identity)

  def isUp2(hostUri: Uri): Boolean =
    (hostUri.host, hostUri.port)
      .mapN { (h, p) =>
        val ip4sHost = Host.fromString(h.toString)
        val ip4sPort = Port.fromInt(p)
        (ip4sHost, ip4sPort).mapN((h, p) => scala.util.Try(new java.net.Socket(h.toString, p.value).close()).isSuccess)
      }
      .flatten
      .fold(false)(identity)
}
