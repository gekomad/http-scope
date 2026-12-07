import com.typesafe.sbt.packager.MappingsHelper.directory

enablePlugins(JavaAppPackaging)

version := "0.0.1"

organization := "com.github.gekomad"
name         := "http-scope"

inThisBuild(
  List(
    scalaVersion      := "3.10.1",
    semanticdbEnabled := true,
    semanticdbVersion := scalafixSemanticdb.revision,
    scalafmtOnCompile := true
  )
)

libraryDependencies += "org.http4s"         %% "http4s-ember-server" % "1.0.0-M50"
libraryDependencies += "org.eclipse.angus"   % "angus-mail"          % "2.0.5"
libraryDependencies += "ch.qos.logback"      % "logback-classic"     % "1.6.10"
libraryDependencies += "com.github.fd4s"    %% "fs2-kafka"           % "3.9.1"
libraryDependencies += "com.github.gekomad" %% "smart-client4s"      % "0.3.2"
libraryDependencies += "com.github.gekomad" %% "itto-csv"            % "2.1.3"
libraryDependencies += "org.typelevel"      %% "munit-cats-effect"   % "2.2.1" % Test

scalacOptions ++= Seq(
  "-Xmax-inlines",
  "300",
  "-language:postfixOps",
  "-deprecation",
  "-feature",
  "-unchecked",
  "-old-syntax",
  "-source",
  "3.7-migration",
  "-rewrite",
  "-Werror",
  "-Wvalue-discard",
  "-Wunused:all",
  "-Wnonunit-statement"
)
 
Universal / packageBin := {
  val converter = fileConverter.value
  println(converter.toPath((Universal / packageBin).value).toFile)
  val destinationZip: sbt.io.syntax.File = file(s"target/${name.value}-${version.value}.zip")
  println(s"ZIP created in: ${destinationZip.getAbsolutePath}")
  IO.copyFile(converter.toPath((Universal / packageBin).value).toFile, destinationZip)
  converter.toVirtualFile(destinationZip.toPath)
}

Universal / mappings ++= {
  val buildSbtFile = (Compile / baseDirectory).value / "build.sbt"
  if (buildSbtFile.exists()) Seq(fileConverter.value.toVirtualFile(buildSbtFile.toPath) -> "build.sbt") else Seq.empty
}
Universal / mappings ++= {
  val converter                  = fileConverter.value
  val files: Seq[(File, String)] = directory(java.io.File("src/main/resources"))
  files.map { pair =>
    val file: File   = pair._1
    val path: String = pair._2
    (converter.toVirtualFile(file.toPath): xsbti.HashedVirtualFileRef) -> path
  }
}
testFrameworks += new TestFramework("munit.Framework")
testOptions += Tests.Setup(() => sys.props("env") = "IT")
Test / parallelExecution := false
