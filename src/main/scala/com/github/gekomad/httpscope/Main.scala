package com.github.gekomad.httpscope

import cats.effect.{IO, IOApp, Resource}
import com.github.gekomad.smartClient4s.model.PropertiesSmartClient4s
import com.github.gekomad.smartClient4s.util.PloggerIO
import com.github.gekomad.httpscope.env.{Env}
import com.github.gekomad.httpscope.kafka.KafkaConsumers.allKafkaConsumersResource
import com.github.gekomad.httpscope.services.Services
import com.github.gekomad.httpscope.util.BumpVersion.appVersion
import com.github.gekomad.smartClient4s.model.FEcontext

object Main extends IOApp.Simple {
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)
  private given Option[FEcontext]        = None

  override val run: IO[Unit] = appVersion.flatMap { version =>
    given PropertiesSmartClient4s = Env.env.propertiesConfig.propertiesSmartClient4s
    val appResource =
      for {
        (_, config) <- Services.startServices(
          Env.env.propertiesConfig.cacheBundleLogChildIndexDefaultTTL,
          Env.env.propertiesConfig.cacheBundleLogChildIndexMaximumSize,
          Env.env.propertiesConfig.clearScheduler
        )
        _ <- allKafkaConsumersResource(using config)
        _ <- Resource.eval(
          logger.info(s"=========================== v.$version ===========================") *>
            logger.info(s"Conf: ${Env.env.propertiesConfig.confFileName} Port: ${Env.env.propertiesConfig.httpPort}")
        )
      } yield ()

    appResource.useForever.handleErrorWith { e =>
      IO.raiseError(new NotImplementedError(s"error starting server ${e.getMessage}"))
    }
  }
}
