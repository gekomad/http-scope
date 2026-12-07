package com.github.gekomad.httpscope

import com.github.gekomad.smartClient4s.Http4sClient
import com.github.gekomad.httpscope.cache.CacheProvider.CacheBundleLogChildIndex

type Error_     = String
type KafkaTopic = String
val tmpFolder: String = System.getProperty("java.io.tmpdir")
case class Config(
  httpClient: Http4sClient,
  caches: CacheBundleLogChildIndex
)
