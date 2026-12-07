package com.github.gekomad.httpscope.services

import cats.effect.*
import cats.syntax.all.*
import io.circe.Json
import io.circe.generic.auto
import io.circe.generic.auto.*
import com.github.gekomad.httpscope.Config
import com.github.gekomad.httpscope.Error_
import com.github.gekomad.httpscope.dao.DaoLogger
import com.github.gekomad.smartClient4s.model.HttpCall
import com.github.gekomad.httpscope.nosql.Nosql
import java.util.UUID
import org.http4s.*
import org.http4s.circe.*
import org.http4s.dsl.io.*
import com.github.gekomad.smartClient4s.util.PloggerIO
import com.github.gekomad.smartClient4s.model.FEcontext
import io.circe.*
import com.github.gekomad.smartClient4s.util.DecoderCirce.given

object Index {
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)

  def index(httpCall: HttpCall)(implicit config: Config, feContext: Option[FEcontext]): IO[Option[Error_]] = {
    // The parent cannot be inserted twice, because the second time there would be no children in the cache, and it would result in a parent being inserted without any children.
    // Kafka might send the same parent twice.
    (if (httpCall.idParent.isDefined) IO(false) else Nosql.existsParent(httpCall.id))
      .flatMap { existsParent =>
        if (existsParent) {
          logger.info(s"parent exists ${httpCall.id}") *> IO(None)
        } else {
          val idx: IO[Unit] = httpCall.idx
            .flatMap(_.flatten.toNel) // Trasforma la List in Option[NonEmptyList]
            .traverse_ { toAppend =>
              val id = httpCall.idParent.getOrElse(httpCall.id)
              config.caches.logIndexCache.append(id, toAppend.map(_.toLowerCase).toList)
            }

          val parent = httpCall.idParent match {
            case Some(_) => // it's a child; I only add it to the cache
              DaoLogger.updateChildren(httpCall) *> IO(None)
            case None => // when a parent arrives, I insert the parent, its children, and the indexed words into OpenSearch, and remove them from the cache
              DaoLogger.updateParent(httpCall) *>
                Nosql.insertParent(httpCall).flatMap { i =>
                  if (i._2 != Created && i._2 != Ok) {
                    logger.error(s"error inserting into opensearch ${i._2} ${i._1.spaces2}") *>
                      IO(Some(s"error inserting into opensearch ${i._2} ${i._1.spaces2}"))
                  } else
                    for {
                      _ <- config.caches.logIndexCache.delete(httpCall.id)
                      _ <- config.caches.logChildrenCache.delete(httpCall.id)
                      a <- IO(None)
                    } yield a
                }
          }
          idx *> parent
        }
      }
  }
  def indexSync(req: Request[IO])(implicit config: Config, feContext: Option[FEcontext]): IO[Option[Error_]] =
    req.as[Json].attempt.flatMap {
      case Left(a) => logger.error(s"is not a Json $a") *> IO(Some(s"is not a Json $a"))
      case Right(json) =>
        json.as[HttpCall] match {
          case Left(value) =>
            logger.error(s"error $value is not a HttpCall ${json.spaces2}") *> IO(Some(value.message))
          case Right(httpCall) => index(httpCall)

        }
    }

}
