package com.github.gekomad.httpscope.env

import org.http4s.Uri
import com.comcast.ip4s.Port
import com.github.gekomad.smartClient4s.model.{CacheConf, HttpClientConf, PropertiesSmartClient4s}
import com.github.gekomad.httpscope.util.toml.ConfFile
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
    val clearScheduler = confFile.getClearSchedulerOption("cache.clearScheduler")
    log.info(s"clearScheduler: $clearScheduler")
    val propertiesTrait = PropertiesTrait(
      confFileName,
      httpPort = confFile.getPort("httpPort"),
      propertiesSmartClient4s = PropertiesSmartClient4s(
        httpClientConf = {
          val h = HttpClientConf(
            timeout = confFile.getSeconds("http_client.timeoutSeconds")
          )
          confFile.getMillsOption("http_client.handShakeTimeoutMill") match {
            case Some(value) => h.copy(handShakeTimeout = value)
            case None        => h
          }
        },
        cacheConf =
          if (!confFile.getBoolean("http_client.cacheEnabled")) None
          else
            Some(
              CacheConf(
                maxSize = confFile.getLongOption("http_client.cacheMaxSize"),
                defaultTTL = confFile.getMillsOption("http_client.cacheDefaultTTLmills"),
                clearScheduler = clearScheduler,
                expireAfterWrite = confFile.getMillsOption("cache.expireAfterWriteMill"),
                expireAfterAccess = confFile.getMillsOption("cache.expireAfterAccessMill")
              )
            ),
        logConf = None // I don't log myself
      ),
      openSearchEnv = OpenSearchEnv(
        openSearchEndpoint = confFile.getUri("opensearch.endpoint"),
        openSearchIndex = confFile.getString("opensearch.index"),
        openSearchResponsePayload = confFile.getString("opensearch.responsePayload"),
        openSearchRequestPayload = confFile.getString("opensearch.requestPayload")
      ),
      kafka = AC2KafkaProperties(
        httpscopeLogTopic = confFile.getString("kafka.httpscopeLogTopic"),
        bootstrapServers = confFile.getUri("kafka.bootstrapServers"),
        consumerGroupId = confFile.getString("kafka.consumerGroupId")
      ),
      cacheBundleLogChildIndexDefaultTTL = confFile.getSeconds("cache.bundleLogChildIndexDefaultTTLseconds"),
      cacheBundleLogChildIndexMaximumSize = confFile.getLongOption("cache.bundleLogChildIndexMaximumSize"),
      credentialsAdmin = confFile.getTuple2("basic_auth.credentialsAdmin"),
      credentials = confFile.getTuple2("basic_auth.credentialsSync"),
      credentialsGui = confFile.getTuple2("basic_auth.credentialsGui"),
      clearScheduler = clearScheduler
    )

    if (!isUp2(propertiesTrait.kafka.bootstrapServers))
      log.error(s"${propertiesTrait.kafka.bootstrapServers} unreachable")
    if (!isUp2(propertiesTrait.openSearchEnv.openSearchEndpoint))
      log.error(s"${propertiesTrait.openSearchEnv.openSearchEndpoint} unreachable")

    propertiesTrait
  }

}
