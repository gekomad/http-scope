package com.github.gekomad.httpscope.kafka

import cats.effect.*
import fs2.kafka.*
import io.circe.generic.auto
import io.circe.generic.auto.*
import io.circe.parser.parse
import com.github.gekomad.httpscope.dao.DaoLogger
import com.github.gekomad.httpscope.env.Env
import com.github.gekomad.smartClient4s.model.HttpCall
import com.github.gekomad.httpscope.services.Index
import com.github.gekomad.httpscope.{Config, Error_, KafkaTopic}
import com.github.gekomad.smartClient4s.util.DecoderCirce.given
import java.util.UUID
import scala.concurrent.duration.*
import com.github.gekomad.smartClient4s.util.PloggerIO
import com.github.gekomad.smartClient4s.model.FEcontext

object KafkaConsumers {
  private implicit val logger: PloggerIO = PloggerIO(this.getClass)
  private given Option[FEcontext]        = None
  private case class IndexWord(id: java.util.UUID, word: String)

  private def processorTopic(
    topic: KafkaTopic,
    record: ConsumerRecord[UUID, String],
    config: Config
  ): IO[Option[Error_]] = {
    val msg = record.value
    val l   = logger.debug(s"msg: $record")

    val a = parse(msg) match {
      case Left(e) => logger.error(s"error parsing message: |$msg| ${e.message}") *> IO(Some(e.message))
      case Right(json) =>
        json.as[HttpCall] match {
          case Left(_) =>
            json.as[IndexWord] match {
              case Left(value) =>
                logger.error(s"Is not a HttpCall nor IndexWord ${json.spaces2}") *> IO(Some(value.message))
              case Right(indexWord) =>
                DaoLogger.index(indexWord.id, indexWord.word)(using config) *> IO(None) // indicizzo una parola
            }
          case Right(httpCall1) =>
            val httpCall = httpCall1.copy(responsePayload = httpCall1.responsePayload.filterNot(_.isBlank))
            val url      = httpCall.url.map(_.take(2000))
            logger.info(
              s"received from topic $topic id: ${httpCall.id} idParent: ${httpCall.idParent} domain: ${httpCall.domain} api: ${httpCall.api} user: ${httpCall.user} info: ${httpCall.info} url: $url"
            ) *> Index.index(httpCall)(using config) // indicizzo un parent o un child
        }
    }
    l *> a

  }
  // Configurazione base del Consumer
  private val consumerSettings: ConsumerSettings[IO, UUID, String] =
    ConsumerSettings(
      keyDeserializer = Deserializer.uuid[IO],
      valueDeserializer = Deserializer.string[IO]
    ).withBootstrapServers(Env.env.propertiesConfig.kafka.bootstrapServers.toString)
      .withAutoOffsetReset(AutoOffsetReset.Earliest)

  private def processRecord(
    topic: KafkaTopic,
    record: ConsumerRecord[UUID, String],
    config: Config,
    f: (KafkaTopic, ConsumerRecord[UUID, String], Config) => IO[Option[Error_]]
  ): IO[Unit] = {
    while (com.github.gekomad.httpscope.KafkaConsumerSuspend.suspendKafkaConsumer) {
      Thread.sleep(10000)
    }

    f(topic, record, config).attempt
      .flatMap {
        case Left(e) =>
          logger.error(s"ERROR from topic: $topic key: ${record.key} value: ${record.value} ${e.getMessage}")
        case Right(_) => logger.debug(s"ok ${record.key} from topic $topic")
      }
      .handleErrorWith { a =>
        logger.error(s"error in kafka consumer ${record.key} ${a.getMessage}")
      }
  }

  private def streamTopic(
    topic: KafkaTopic,
    consumer: KafkaConsumer[IO, UUID, String],
    config: Config,
    f: (KafkaTopic, ConsumerRecord[UUID, String], Config) => IO[Option[Error_]]
  ): IO[Unit] =
    consumer.subscribeTo(topic.toString) *>
      consumer.stream
        .evalMap { committable =>
          processRecord(topic, committable.record, config, f).as(committable.offset)
        }
        .through(commitBatchWithin(500, 10.seconds))
        .compile
        .drain

  def allKafkaConsumersResource(implicit config: Config): Resource[IO, Unit] = {

    val consumerAResource =
      KafkaConsumer
        .resource(consumerSettings.withGroupId(Env.env.propertiesConfig.kafka.consumerGroupId))
        .evalTap(_ => logger.info(s"Consumer started on topic ${Env.env.propertiesConfig.kafka.httpscopeLogTopic}"))
        .flatMap { c =>
          streamTopic(
            Env.env.propertiesConfig.kafka.httpscopeLogTopic,
            c,
            config,
            processorTopic
          ).background
        }

    consumerAResource.map(_ => ())

  }
}
