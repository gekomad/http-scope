package com.github.gekomad.httpscope.cache

import cats.effect.*
import cats.implicits.*
import com.github.gekomad.smartClient4s.cache.CacheTrait
import com.github.gekomad.smartClient4s.cache.caffeine.{CaffeineScheduler, CatsCaffeine}
import com.github.gekomad.smartClient4s.model.PropertiesSmartClient4s
import com.github.gekomad.smartClient4s.util.PloggerIO
import com.github.gekomad.httpscope.env.Env
import com.github.gekomad.smartClient4s.model.FEcontext
import com.github.gekomad.smartClient4s.model.HttpCall

import java.time.LocalTime
import java.util.UUID
import scala.concurrent.duration.*

object CacheProvider {
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)
  private given Option[FEcontext]        = None
  def create[A, B](
    name: Option[String],
    defaultTTL: Option[FiniteDuration],
    maximumSize: Option[Long],
    clearScheduler: Option[CaffeineScheduler | LocalTime]
  )(using propertiesSmartClient4s: PropertiesSmartClient4s): Resource[IO, CacheTrait[A, B]] = {
    assume(Env.env.propertiesConfig.propertiesSmartClient4s.cacheConf.isDefined)
    CatsCaffeine[A, B](name, defaultTTL, maximumSize, clearScheduler) match {
      case Some(x) => Resource.make(IO(x)) { cache => logger.info(s"${cache.cacheName} terminated.") }
      case None    => ???
    }
  }

  case class CacheBundleLogChildIndex(
    logChildrenCache: CacheTrait[UUID, List[HttpCall]],
    logIndexCache: CacheTrait[UUID, List[String]]
  )

  object CacheBundleLogChildIndex {
    def apply(
      defaultTTL: Option[FiniteDuration],
      maximumSize: Option[Long],
      clearScheduler: Option[CaffeineScheduler | LocalTime]
    ): Resource[IO, CacheBundleLogChildIndex] = {
      given PropertiesSmartClient4s = Env.env.propertiesConfig.propertiesSmartClient4s

      (
        create[UUID, List[HttpCall]](Some("ChildLogs"), defaultTTL, maximumSize, clearScheduler),
        create[UUID, List[String]](Some("WordIndex"), defaultTTL, maximumSize, clearScheduler)
      ).mapN(CacheBundleLogChildIndex.apply)
    }
  }
}
