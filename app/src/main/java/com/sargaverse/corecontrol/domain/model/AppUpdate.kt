package com.sargaverse.corecontrol.domain.model

/**
 * A newer CoreControl release found on GitHub.
 *
 * [version] is the release tag without the leading "v" (e.g. "1.2.0").
 * [downloadUrl] points at the release APK asset when one is attached,
 * otherwise it falls back to the release page ([releaseUrl]).
 */
data class AppUpdate(
    val version: String,
    val releaseUrl: String,
    val downloadUrl: String,
    val releaseNotes: String
)
