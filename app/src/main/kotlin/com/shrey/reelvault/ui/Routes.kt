package com.shrey.reelvault.ui

import android.net.Uri
import androidx.navigation.NavController
import com.shrey.reelvault.data.Availability
import com.shrey.reelvault.data.ReelQuery
import com.shrey.reelvault.data.Sort

object Routes {
    const val FEED = "feed"
    const val LIBRARY = "library"
    const val CREATORS = "creators"
    const val INSIGHTS = "insights"
    const val SETTINGS = "settings"
    const val PLAYER = "player?q={q}&start={start}"
    const val LIST = "list?title={title}&q={q}"
    const val CREATOR = "creator/{id}"
    const val COLLECTION = "collection/{id}"
    const val REEL = "reel/{id}"
}

/** ReelQuery <-> a compact string that survives being a nav argument. */
object QueryCodec {
    fun encode(q: ReelQuery): String = buildList {
        q.creatorId?.let { add("creator" to it) }
        q.category?.let { add("category" to it) }
        q.tag?.let { add("tag" to it) }
        q.collectionId?.let { add("collection" to it) }
        q.audioId?.let { add("audio" to it) }
        if (q.favoritesOnly) add("fav" to "1")
        q.search?.takeIf { it.isNotBlank() }?.let { add("search" to it) }
        if (q.availability != Availability.ANY) add("avail" to q.availability.name)
        if (q.forgotten) add("forgotten" to "1")
        add("sort" to q.sort.name)
        if (q.shuffleSeed != 0L) add("seed" to q.shuffleSeed.toString())
    }.joinToString("&") { (k, v) -> "$k=${Uri.encode(v)}" }

    fun decode(s: String?): ReelQuery {
        if (s.isNullOrBlank()) return ReelQuery()
        val m = s.split("&").mapNotNull {
            val i = it.indexOf('='); if (i < 0) null else it.substring(0, i) to Uri.decode(it.substring(i + 1))
        }.toMap()
        return ReelQuery(
            creatorId = m["creator"], category = m["category"], tag = m["tag"], collectionId = m["collection"],
            audioId = m["audio"], favoritesOnly = m["fav"] == "1", search = m["search"],
            availability = m["avail"]?.let { runCatching { Availability.valueOf(it) }.getOrNull() } ?: Availability.ANY,
            forgotten = m["forgotten"] == "1",
            sort = m["sort"]?.let { runCatching { Sort.valueOf(it) }.getOrNull() } ?: Sort.NEWEST,
            shuffleSeed = m["seed"]?.toLongOrNull() ?: 0L,
        )
    }
}

fun NavController.openPlayer(q: ReelQuery, startId: String?) =
    navigate("player?q=${Uri.encode(QueryCodec.encode(q))}&start=${startId.orEmpty()}")

fun NavController.openList(title: String, q: ReelQuery) =
    navigate("list?title=${Uri.encode(title)}&q=${Uri.encode(QueryCodec.encode(q))}")

fun NavController.openReel(id: String) = navigate("reel/$id")
fun NavController.openCreator(id: String) = navigate("creator/$id")
fun NavController.openCollection(id: String) = navigate("collection/$id")
