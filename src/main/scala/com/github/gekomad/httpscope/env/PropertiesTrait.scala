package com.github.gekomad.httpscope.env

import org.http4s.Uri
import com.comcast.ip4s.Port
import com.github.gekomad.smartClient4s.model.{CacheConf, HttpClientConf, PropertiesSmartClient4s}
import com.github.gekomad.httpscope.util.ConfFile
import com.github.gekomad.httpscope.util.Net.isUp2
import com.github.gekomad.smartClient4s.cache.caffeine.CaffeineScheduler
import org.slf4j.{Logger, LoggerFactory}
import java.time.LocalTime
import scala.concurrent.duration.FiniteDuration

case class AC2KafkaProperties(httpscopeLogTopic: String, bootstrapServers: Uri, consumerGroupId: String)
case class OpenSearchEnv(
  openSearchEndpoint: Uri,
  openSearchIndex: String,
  openSearchResponsePayload: String,
  openSearchRequestPayload: String
)

case class PropertiesTrait(
  confFileName: String,
  httpPort: Port,
  propertiesSmartClient4s: PropertiesSmartClient4s,
  openSearchEnv: OpenSearchEnv,
  kafka: AC2KafkaProperties,
  cacheBundleLogChildIndexDefaultTTL: FiniteDuration,
  cacheBundleLogChildIndexMaximumSize: Option[Long],
  credentialsAdmin: (String, String),
  credentials: (String, String),
  credentialsGui: (String, String),
  clearScheduler: Option[CaffeineScheduler | LocalTime]
)
object PropertiesTrait {
  private val log: Logger = LoggerFactory.getLogger(this.getClass)
  def apply(confFileName: String): PropertiesTrait = {

    val confFile       = ConfFile(confFileName)
    val clearScheduler = confFile.getClearSchedulerOption("clearScheduler")
    log.info(s"clearScheduler: $clearScheduler")
    val propertiesTrait = PropertiesTrait(
      confFileName,
      httpPort = confFile.getPort("httpPort"),
      propertiesSmartClient4s = PropertiesSmartClient4s(
        httpClientConf = {
          val h = HttpClientConf(
            timeout = confFile.getSeconds("httpClientTimeoutSeconds")
          )
          confFile.getMillsOption("httpClientHandShakeTimeoutMill") match {
            case Some(value) => h.copy(handShakeTimeout = value)
            case None        => h
          }
        },
        cacheConf =
          if (!confFile.getBoolean("httpClientCacheEnabled")) None
          else
            Some(
              CacheConf(
                maxSize = confFile.getLongOption("httpClientCacheMaxSize"),
                defaultTTL = confFile.getMillsOption("httpClientCacheDefaultTTLmills"),
                clearScheduler = clearScheduler,
                expireAfterWrite = confFile.getMillsOption("expireAfterWriteMill"),
                expireAfterAccess = confFile.getMillsOption("expireAfterAccessMill")
              )
            ),
        logConf = None // I don't log myself
      ),
      openSearchEnv = OpenSearchEnv(
        openSearchEndpoint = confFile.getUri("openSearchEndpoint"),
        openSearchIndex = confFile.getString("openSearchIndex"),
        openSearchResponsePayload = confFile.getString("openSearchResponsePayload"),
        openSearchRequestPayload = confFile.getString("openSearchRequestPayload")
      ),
      kafka = AC2KafkaProperties(
        httpscopeLogTopic = confFile.getString("kafkaHttpscopeLogTopic"),
        bootstrapServers = confFile.getUri("kafkaBootstrapServers"),
        consumerGroupId = confFile.getString("kafkaConsumerGroupId")
      ),
      cacheBundleLogChildIndexDefaultTTL = confFile.getSeconds("cacheBundleLogChildIndexDefaultTTLseconds"),
      cacheBundleLogChildIndexMaximumSize = confFile.getLongOption("cacheBundleLogChildIndexMaximumSize"),
      credentialsAdmin = confFile.getTuple2("credentialsAdmin"),
      credentials = confFile.getTuple2("credentialsSync"),
      credentialsGui = confFile.getTuple2("credentialsGui"),
      clearScheduler = clearScheduler
    )

    if (!isUp2(propertiesTrait.kafka.bootstrapServers))
      log.error(s"${propertiesTrait.kafka.bootstrapServers} unreachable")
    if (!isUp2(propertiesTrait.openSearchEnv.openSearchEndpoint))
      log.error(s"${propertiesTrait.openSearchEnv.openSearchEndpoint} unreachable")

    propertiesTrait
  }

}
