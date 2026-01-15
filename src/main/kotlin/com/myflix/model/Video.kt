package com.myflix.model

import jakarta.persistence.*
import java.util.UUID

enum class ProcessingStatus {
    PENDING, PROCESSING, COMPLETED, FAILED
}

@Entity
@Table(name = "videos")
data class Video(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null,

    val title: String,

    @Column(name = "file_path")
    val filePath: String, // Path to original file

    @Column(name = "hls_path")
    var hlsPath: String? = null, // Path to .m3u8 playlist

    @Enumerated(EnumType.STRING)
    var status: ProcessingStatus = ProcessingStatus.PENDING
)
