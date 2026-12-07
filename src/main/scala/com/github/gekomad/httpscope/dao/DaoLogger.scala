package com.github.gekomad.httpscope.dao

import cats.effect.IO
import com.github.gekomad.smartClient4s.cache.CacheTrait
import com.github.gekomad.smartClient4s.model.FEcontext
import com.github.gekomad.httpscope.Config
import com.github.gekomad.smartClient4s.model.HttpCall
import com.github.gekomad.smartClient4s.util.PloggerIO
import com.github.gekomad.httpscope.nosql.Nosql

import java.util.UUID

object DaoLogger {
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)

  def index(idParent: UUID, word: String)(implicit config: Config, feContext: Option[FEcontext]): IO[Unit] =
    logger.debug(s"index $idParent $word") *>
      config.caches.logIndexCache.append(idParent, List(word.toLowerCase))

  def readChildren(logChildrenCache: CacheTrait[UUID, List[HttpCall]], idParent: UUID)(implicit
    feContext: Option[FEcontext]
  ): IO[List[HttpCall]] =
    logChildrenCache.get(idParent).map(_.getOrElse(Nil))

  def expire(parentId: UUID)(implicit
    logChildrenCache: CacheTrait[UUID, List[HttpCall]],
    logIndexCache: CacheTrait[UUID, List[String]],
    feContext: Option[FEcontext]
  ): IO[Unit] = {
    val a = for {
      _ <- logIndexCache.delete(parentId)
      _ <- logChildrenCache.delete(parentId)
    } yield ()
    logger.debug(s"expire $parentId") *> a
  }

  def updateParent(parent: HttpCall)(implicit config: Config, feContext: Option[FEcontext]): IO[Unit] = {
    val a = for {
      _ <- Nosql.insertRequestPayload(parent.id, parent.requestPayload)
      _ <- Nosql.insertResponsePayload(parent.id, parent.responsePayload)
    } yield ()
    logger.debug(s"update request/response parent_id ${parent.id}") *> a
  }

  def updateChildren(child: HttpCall)(implicit config: Config, feContext: Option[FEcontext]): IO[Unit] = {
    val a = child.idParent match {
      case Some(idParent) =>
        for {
          _ <- Nosql.insertRequestPayload(child.id, child.requestPayload)
          _ <- Nosql.insertResponsePayload(child.id, child.responsePayload)
          _ <- config.caches.logChildrenCache.append(idParent, List(child))
        } yield ()

      case None =>
        logger.error(s"idParent doesn't exist $child")
    }
    logger.debug(s"updateChildren $child") *> a
  }

  def readIndexed(idParent: UUID)(implicit config: Config, feContext: Option[FEcontext]): IO[List[String]] =
    config.caches.logIndexCache.get(idParent).map(_.getOrElse(Nil))

}
