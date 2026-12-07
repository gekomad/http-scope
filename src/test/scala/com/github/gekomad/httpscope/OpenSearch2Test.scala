package com.github.gekomad.httpscope

import com.github.gekomad.smartClient4s.model.LogDirection
import io.circe.HCursor
import io.circe.generic.auto.*
import com.github.gekomad.httpscope
import com.github.gekomad.httpscope.gui.Model.{Data, Log}
import com.github.gekomad.httpscope.nosql.hits

class OpenSearch2Test extends munit.FunSuite {

  test("test payload".ignore) {
    val json1 =
      """{
        |   "took":5,
        |   "timed_out":false,
        |   "_shards":{
        |      "total":1,
        |      "successful":1,
        |      "skipped":0,
        |      "failed":0
        |   },
        |   "hits":{
        |      "total":{
        |         "value":1,
        |         "relation":"eq"
        |      },
        |      "max_score":1.0,
        |      "hits":[
        |         {
        |            "_index":"httpscope_dev",
        |            "_id":"19ca14ee-1af2-4fd9-a3bf-b6f5d36564f3",
        |            "_score":1.0,
        |            "_source":{
        |               "ids":[
        |                  "9be1c55c-8be3-4750-b8e8-ef347bcae414",
        |                  "4848982f-286b-4b27-9f68-2657c006f6ac",
        |                  "8931c28d-bd87-495a-b55e-ccddd963e16b",
        |                  "1a6e9244-9df9-42b1-85e3-bf1169da2dca",
        |                  "R57812793"
        |               ],
        |               "id":"59ca14ee-1af2-4fd9-a3bf-b6f5d36564f3",
        |               "direction":"in",
        |               "modify_date":"2020-10-28T15:41:43.056634",
        |               "error":false,
        |               "status":202,
        |               "domain":"commission",
        |               "endpoint":"commission",
        |               "method":"gandal.mq.kafka.KafkaConsumers$",
        |               "has_request_payload":false,
        |               "has_response_payload":false,
        |               "children":[
        |                  {
        |                     "id":"9be1c55c-8be3-4750-b8e8-ef347bcae414",
        |                     "direction":"out",
        |                     "modify_date":"2020-10-28T15:41:43.065708",
        |                     "error":false,
        |                     "status":202,
        |                     "domain":"commission",
        |                     "endpoint":"http://localhost:9102/api/activation",
        |                     "method":"POST",
        |                     "has_request_payload":false,
        |                     "has_response_payload":false
        |                  },
        |                  {
        |                     "id":"4848982f-286b-4b27-9f68-2657c006f6ac",
        |                     "direction":"out",
        |                     "modify_date":"2020-10-28T15:41:43.076024",
        |                     "error":false,
        |                     "status":202,
        |                     "domain":"commission",
        |                     "endpoint":"http://localhost:9102/api/activation",
        |                     "method":"POST",
        |                     "has_request_payload":false,
        |                     "has_response_payload":false
        |                  },
        |                  {
        |                     "id":"8931c28d-bd87-495a-b55e-ccddd963e16b",
        |                     "direction":"out",
        |                     "modify_date":"2020-10-28T15:41:43.083720",
        |                     "error":false,
        |                     "status":202,
        |                     "domain":"commission",
        |                     "endpoint":"http://localhost:9102/api/activation",
        |                     "method":"POST",
        |                     "has_request_payload":false,
        |                     "has_response_payload":false
        |                  },
        |                  {
        |                     "id":"1a6e9244-9df9-42b1-85e3-bf1169da2dca",
        |                     "direction":"out",
        |                     "modify_date":"2020-10-28T15:41:43.092464",
        |                     "error":false,
        |                     "status":202,
        |                     "domain":"commission",
        |                     "endpoint":"http://localhost:9102/api/activation",
        |                     "method":"POST",
        |                     "has_request_payload":false,
        |                     "has_response_payload":false
        |                  }
        |               ]
        |            }
        |         }
        |      ]
        |   }
        |}""".stripMargin

    import io.circe.parser.parse

    val json = parse(json1).getOrElse(???)

    val cursor: HCursor = json.hcursor
    val tot             = cursor.downField("hits").downField("total").downField("value").as[Int].getOrElse(-1)

    val x1 = cursor.downField("hits").downField("hits")

    val httpCallList = x1
      .as[List[hits]]
      .map { a =>
        a.flatMap { p =>
          val s1 = p._source
          val a = Data(
            log = Log(),
            id = s1.id.toString,
            modifyDate = s1.modify_date.format(Data.formatter),
            idParent = None,
            direction =
              if (s1.direction == LogDirection.out && s1.method == "GET" && !s1.has_response_payload) "inout"
              else s1.direction.direction,
            error = s1.error,
            responseStatus = s1.status,
            domain = s1.domain,
            url = s1.endpoint.map(url => s"(${s1.method}) $url"),
            user = s1.user,
            api = s1.api,
            line = s1.line.map(_.spaces2),
            idRequest = if (s1.has_request_payload) Some(s1.id.toString) else None,
            idResponse = if (s1.has_response_payload) Some(s1.id.toString) else None,
            info1 = s1.info,
            session = s1.session,
            fromCache = s1.fromCache,
            timeMills = s1.timeMills
          )

          val b = s1.children.map(s =>
            Data(
              log = Log(),
              id = s.id.toString,
              modifyDate = s.modify_date.format(Data.formatter),
              idParent = Some(s1.id.toString),
              direction =
                if (s.direction == LogDirection.out && s.method == "GET" && !s1.has_response_payload) "inout"
                else s.direction.direction,
              error = s.error,
              responseStatus = s.status,
              domain = s.domain,
              url = s.endpoint.map(url => s"(${s.method}) $url"),
              user = s.user,
              api = s.api,
              line = s.line.map(_.spaces2),
              idRequest = if (s.has_request_payload) Some(s.id.toString) else None,
              idResponse = if (s.has_response_payload) Some(s.id.toString) else None,
              info1 = s.info,
              session = s.session,
              fromCache = s.fromCache,
              timeMills = s.timeMills
            )
          )
          a :: b.reverse
        }
      }
    val l = httpCallList match {
      case Left(e) =>
        print(e)

        Nil
      case Right(value) =>
        print(value)
    }
    val x = (tot, l)

    x
  }

}
