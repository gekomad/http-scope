package com.github.gekomad.httpscope

/** Used only during shutdown
  */
object KafkaConsumerSuspend {
  @volatile var suspendKafkaConsumer: Boolean = false
}
