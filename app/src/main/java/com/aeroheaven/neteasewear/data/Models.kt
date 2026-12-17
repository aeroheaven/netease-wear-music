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
    /** 曲目数；推荐位接口不返回这个字段，为 0 表示「未知」，不能拿播放量顶替 */
    val trackCount: Int,
    val creator: String,
    /** 播放量（推荐歌单接口给的是 playCount） */
    val playCount: Long = 0,
) {
    /** 一行副标题：有曲目数就显示「N 首」，否则显示「xx万 播放」 */
    val sizeLabel: String
        get() = when {
            trackCount > 0 -> "$trackCount 首"
            playCount > 0 -> "${formatPlayCount(playCount)} 播放"
            else -> "歌单"
        }

    val byLine: String get() = if (creator.isBlank()) sizeLabel else "$sizeLabel · $creator"
}

/** 12345678 -> 1234.6万 */
fun formatPlayCount(count: Long): String = when {
    count >= 100_000_000 -> "%.1f亿".format(count / 100_000_000.0)
    count >= 10_000 -> "%.1f万".format(count / 10_000.0)
    else -> count.toString()
}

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

/** 检查更新的结果 */
data class UpdateInfo(
    val latest: String,
    val hasUpdate: Boolean,
    val apkUrl: String,
    /** Release 正文的前几行，够在表盘上说明「为什么要更」*/
    val notes: String,
    /** 这次是从哪个源拿到的：直连 / 镜像 */
    val via: String = "",
    /** APK 字节数，用来显示进度和校验是否下完 */
    val apkBytes: Long = 0L,
)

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
