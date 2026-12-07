package com.github.gekomad.httpscope

import cats.effect.{IO, Resource, Temporal}
import com.github.gekomad.smartClient4s.model.{FEcontext, PropertiesSmartClient4s, UriAndOpt}
import com.github.gekomad.smartClient4s.util.Retry
import io.circe.Json
import io.circe.parser.parse
import com.github.gekomad.httpscope.Util.fetchFile
import com.github.gekomad.httpscope.env.Env
import com.github.gekomad.httpscope.kafka.KafkaConsumers.allKafkaConsumersResource
import com.github.gekomad.httpscope.nosql.Nosql
import com.github.gekomad.httpscope.services.Services
import munit.CatsEffectSuite
import org.http4s.*
import org.http4s.dsl.io.*
import org.http4s.implicits.uri

import scala.concurrent.duration.{DurationInt, FiniteDuration, NANOSECONDS}

class OpenSearchTest extends CatsEffectSuite {

  private given Retry                   = Retry(1, 2.second)
  private given PropertiesSmartClient4s = Env.env.propertiesConfig.propertiesSmartClient4s
  private given Option[FEcontext]       = None

  test("openSearch write/read") {

    val testLogic: Resource[IO, Unit] =
      for {
        (_, config) <- Services.startServices(
          cacheBundleLogChildIndexDefaultTTL = FiniteDuration(Long.MaxValue, NANOSECONDS),
          cacheBundleLogChildIndexMaximumSize = None,
          cacheClearScheduler = None,
          shutdownTimeout = 0.seconds
        )
        _ <- allKafkaConsumersResource(using config)
        _ <- Resource.eval {

          val uriKafka = UriAndOpt(uri = Uri.unsafeFromString("http://localhost:8000/log"))

          def readUntilFound(id: String, maxTries: Int): IO[List[Boolean]] = {
            val query =
              s"""{
                 |  "query": {
                 |    "bool": {
                 |      "must": [
                 |        {
                 |          "term": {
                 |            "ids": {
                 |              "value": "$id"
                 |            }
                 |          }
                 |        }
                 |      ]
                 |    }
                 |  }
                 |}
                 |""".stripMargin

            val url = UriAndOpt(uri = uri"http://localhost:9200/httpscope_it/_search?sort=modify_date:desc&size=10")
            val queryJson = io.circe.parser.parse(query).getOrElse(throw new Exception("Error parsing query"))

            Nosql.fetch(url, queryJson)(using config).flatMap { case (_, results) =>
              if (results.size == 2) {
                val a = results.map(a =>
                  List("451853e7-de77-4eee-a69e-eeecb811d5cb", "67c37e50-43d6-450e-82b9-68a3a4b6fbaf").contains(a.id)
                )
                IO(a)
              } else if (maxTries <= 0) {
                IO.raiseError(new AssertionError(s"Failed to find ID $id in OpenSearch"))
              } else {
                Temporal[IO].sleep(1000.millis) *> readUntilFound(id, maxTries - 1)
              }
            }
          }

          for {
            jsonParent <- fetchFile("/open_search/parent1.json").map(a =>
              parse(a).getOrElse(throw new Exception("Error parsing JSON"))
            )
            jsonChild <- fetchFile("/open_search/child1.json").map(a =>
              parse(a).getOrElse(throw new Exception("Error parsing JSON"))
            )
            jsonIndex <- fetchFile("/open_search/index1.json").map(a =>
              parse(a).getOrElse(throw new Exception("Error parsing JSON"))
            )
            response1 <- config.httpClient.call[Json, Unit](uriKafka, POST, Some(jsonChild))
            _ = assertEquals(response1._2, Ok, s"Write child failed with status ${response1._2}")
            response2 <- config.httpClient.call[Json, Unit](uriKafka, POST, Some(jsonIndex))
            _ = assertEquals(response2._2, Ok, s"Write index failed with status ${response2._2}")
            response3 <- config.httpClient.call[Json, Unit](uriKafka, POST, Some(jsonParent))
            _ = assertEquals(response3._2, Ok, s"Write parent failed with status ${response3._2}")
            search1 <- readUntilFound("451853e7-de77-4eee-a69e-eeecb811d5cb", maxTries = 10)
            _       <- IO(assert(search1 == List(true, true)))
            search2 <- readUntilFound("67c37e50-43d6-450e-82b9-68a3a4b6fbaf", maxTries = 10)
            _       <- IO(assert(search2 == List(true, true)))
            search3 <- readUntilFound("d1bebb2af449", maxTries = 10)
            _       <- IO(assert(search3 == List(true, true)))
          } yield ()
        }
      } yield ()
    testLogic.use_
  }

}
