package com.myflix.service

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.file.Path

@Service
class TranscodingService {

    private val logger = LoggerFactory.getLogger(TranscodingService::class.java)

    fun transcodeToHls(source: Path, outputDir: Path): String {
        val outputPath = outputDir.resolve("index.m3u8")
        
        // Command to create HLS segments
        // -i source: input
        // -codec:v libx264: H.264 video codec
        // -codec:a aac: AAC audio
        // -hls_time 10: 10 second chunks
        // -hls_playlist_type vod: Video on Demand
        // -hls_segment_filename: naming pattern for chunks
        
        val command = listOf(
            "ffmpeg",
            "-i", source.toAbsolutePath().toString(),
            "-codec:v", "libx264",
            "-codec:a", "aac",
            "-hls_time", "10",
            "-hls_playlist_type", "vod",
            "-hls_segment_filename", outputDir.resolve("segment_%03d.ts").toAbsolutePath().toString(),
            outputPath.toAbsolutePath().toString()
        )

        logger.info("Starting transcoding: ${command.joinToString(" ")}")

        val processBuilder = ProcessBuilder(command)
        processBuilder.redirectErrorStream(true)
        val process = processBuilder.start()

        // Read output to prevent blocking
        BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                logger.debug(line)
            }
        }

        val exitCode = process.waitFor()
        if (exitCode != 0) {
            throw RuntimeException("FFmpeg exited with code $exitCode")
        }

        logger.info("Transcoding complete: $outputPath")
        return "index.m3u8" // Return relative filename
    }
}
