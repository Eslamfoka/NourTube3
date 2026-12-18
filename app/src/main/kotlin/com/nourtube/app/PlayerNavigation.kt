package com.nourtube.app

/**
 * Whether [videoId] can safely become the `{videoId}` segment of the `player/{videoId}` route.
 *
 * Every id the app produces — YouTube ids (`dQw4w9WgXcQ`), external-media ids (`ext_…`), phone
 * media ids, IPTV direct ids (URL-safe Base64, no padding) — is a single path-safe token. Anything
 * else came from a broken intent extra, a share payload or a stale notification, and navigating
 * with it either lands on the literal route `player/` (the 2026-12-10 cold-start crash) or matches
 * no destination at all, which makes `NavController.navigate` throw. Such ids are dropped: the tap
 * then simply opens the app instead of killing it.
 */
fun isNavigablePlayerVideoId(videoId: String?): Boolean {
    if (videoId.isNullOrBlank() || videoId.length > MAX_VIDEO_ID_LENGTH) return false
    return videoId.none { it.isWhitespace() || it.isISOControl() || it in ROUTE_BREAKING_CHARS }
}

/** Characters that would split or end the route's path segment (and `%` would be mis-decoded). */
private val ROUTE_BREAKING_CHARS = setOf('/', '?', '#', '&', '%', '{', '}', '\\')

/** Generous: an IPTV direct id is a Base64'd stream URL, the longest id the app makes. */
private const val MAX_VIDEO_ID_LENGTH = 4096

/**
 * Best-effort recovery of a navigable player id from a value [isNavigablePlayerVideoId] rejects
 * -- the NourTube3 return-to-player fix (2026-12-18).
 *
 * The Dec-2026 navigation hardening silently DROPPED any id the gate rejected. For taps that
 * originate outside the app (a share payload, an untrusted deep link) dropping is right. But the
 * mini-player tap and the media-notification tap carry the id of the video the app's OWN session
 * is playing, and when that id reaches the gate in a non-token form (a watch URL, an id with a
 * query suffix, an encoded form) the tap died with no feedback at all -- the owner report behind
 * NourTube3: "tapping the background player / notification no longer returns to the video".
 * Recovery order: the value itself if it already passes; a YouTube id embedded in a URL form
 * (`v=`, `youtu.be/`, `/shorts/`, `/embed/`, `/live/`); the last path segment with any query or
 * fragment stripped. Only a value with no recoverable id at all (blank/garbage -- the original
 * 2026-12-10 crash class) still returns null and is dropped.
 */
fun recoverNavigablePlayerVideoId(raw: String?): String? {
    if (isNavigablePlayerVideoId(raw)) return raw
    val candidate = raw?.trim().orEmpty()
    if (candidate.isEmpty()) return null
    for (pattern in VIDEO_ID_PATTERNS) {
        pattern.find(candidate)?.let { return it.groupValues[1] }
    }
    val segment = candidate.substringAfterLast('/')
        .substringBefore('?').substringBefore('#').substringBefore('&')
    return segment.takeIf { isNavigablePlayerVideoId(it) }
}

private val VIDEO_ID_PATTERNS = listOf(
    Regex("[?&]v=([A-Za-z0-9_-]{6,})"),
    Regex("youtu\\.be/([A-Za-z0-9_-]{6,})"),
    Regex("/(?:shorts|embed|live|v)/([A-Za-z0-9_-]{6,})"),
)
