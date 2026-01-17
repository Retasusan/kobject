package com.retasusan

import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.retasusan.model.HealthResponse
import com.retasusan.model.ObjectMeta
import io.ktor.utils.io.*
import io.ktor.http.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


fun Application.configureRouting() {
    routing {
        // health (JSON)
        get("/health") {
            call.respond(HealthResponse("running"))
        }

        // PUT /objects/{key}
        put("/objects/{key...}") {
            val key = call.parameters.getAll("key")?.joinToString("/") ?: run {
                call.respond(HttpStatusCode.BadRequest, "missing key")
                return@put
            }

            if (key.contains("..")) {
                call.respond(HttpStatusCode.BadRequest, "invalid key")
                return@put
            }

            // ★ contentType 衝突回避
            val reqContentType = call.request.headers["Content-Type"]

            val baseDir = File("data")
            val targetFile = File(baseDir, key)
            val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")

            targetFile.parentFile?.mkdirs()

            val size = withContext(Dispatchers.IO) {
                val channel = call.request.receiveChannel()
                tmpFile.outputStream().use { out ->
                    var total = 0L
                    val buffer = ByteArray(8 * 1024)

                    while (!channel.isClosedForRead) {
                        val read = channel.readAvailable(buffer)
                        if (read > 0) {
                            out.write(buffer, 0, read)
                            total += read
                        }
                    }
                    total
                }
            }

            Files.move(
                tmpFile.toPath(),
                targetFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )

            val meta = ObjectMeta(
                key = key,
                size = size,
                contentType = reqContentType,
                updatedAt = Instant.now().toString()
            )

            call.respond(HttpStatusCode.Created, meta)
        }

        // GET /objects/{key}
        get("/objects/{key...}") {
            val key = call.parameters.getAll("key")?.joinToString("/") ?: run {
                call.respond(HttpStatusCode.BadRequest, "missing key")
                return@get
            }

            // パストラバーサル最低限対策
            if (key.contains("..")) {
                call.respond(HttpStatusCode.BadRequest, "invalid key")
                return@get
            }

            val file = File("data", key)

            if (!file.exists() || !file.isFile) {
                call.respond(HttpStatusCode.NotFound, "object not found")
                return@get
            }

            // Content-Type を推測（最低限）
            val contentType = ContentType.defaultForFile(file)

            call.response.header(
                HttpHeaders.ContentType,
                contentType.toString()
            )
            call.response.header(
                HttpHeaders.ContentLength,
                file.length().toString()
            )

            // バイナリをそのまま返す
            call.respondFile(file)
        }
    }
}
