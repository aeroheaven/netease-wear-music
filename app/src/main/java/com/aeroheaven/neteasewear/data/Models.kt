package com.aeroheaven.neteasewear.data

/** 歌曲 */
data class Song(
    val id: Long,
    val name: String,
    val artist: String,
    val album: String,
    val cover: String,
    val durationMs: Long,
    /** 1 = VIP, 4 = 付费专辑, 8 = 低音质试听 */
    val fee: Int = 0,
    /** 歌手 / 专辑 id，用于「查看歌手」「查看专辑」 */
    val artistId: Long = 0,
    val albumId: Long = 0,
)

/** 歌单 */
data class Playlist(
    val id: Long,
    val name: String,
    val cover: String,
    val trackCount: Int,
    val creator: String,
)

/** 歌手 */
data class Artist(val id: Long, val name: String, val cover: String)

/** 专辑 */
data class Album(val id: Long, val name: String, val artist: String, val cover: String)

/** 分类搜索结果（单曲 / 歌单 / 歌手 / 专辑） */
data class SearchResult(
    val songs: List<Song> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
) {
    val isEmpty: Boolean get() = songs.isEmpty() && playlists.isEmpty() && artists.isEmpty() && albums.isEmpty()
}

/** 当前账号 */
data class Profile(
    val uid: String,
    val nickname: String,
    val avatar: String,
)

/** 一条评论 */
data class Comment(
    val id: Long,
    val nickname: String,
    val avatar: String,
    val content: String,
    val likedCount: Int,
    val time: Long,
    val hot: Boolean = false,
    val replyTo: String? = null,
    /** 当前账号是否已点赞，用于「点一次赞、再点取消」 */
    val liked: Boolean = false,
    /** 评论作者 uid，用于判断「能不能删自己的评论」 */
    val userId: Long = 0,
)

/** 歌词：原文 + 翻译（网易云 `lrc` / `tlyric`） */
data class Lyric(
    val lrc: String,
    val translation: String = "",
) {
    val hasTranslation: Boolean get() = translation.isNotBlank()
}

class NcmException(message: String) : Exception(message)
