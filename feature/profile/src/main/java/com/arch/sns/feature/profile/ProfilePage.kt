package com.arch.sns.feature.profile

import android.content.res.AssetManager
import org.json.JSONObject

data class ProfilePage(
    val handle: String,
    val avatar: String,
    val stats: List<ProfileStat>,
    val tastes: List<ProfileTaste>,
    val filters: List<ProfileFilter>,
    val entries: List<ProfileEntry>,
)

data class ProfileStat(
    val value: String,
    val label: String,
)

data class ProfileTaste(
    val label: String,
    val tone: String,
)

data class ProfileFilter(
    val id: String,
    val label: String,
    val count: String?,
)

data class ProfileEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val date: String,
    val badge: String,
    val tone: String,
    val image: String,
    val keywords: List<String>,
    val saved: Boolean,
)

object ProfileJson {
    fun load(assets: AssetManager): ProfilePage =
        decode(assets.open("profile/seowoo.json").bufferedReader().use { it.readText() })

    fun decode(text: String): ProfilePage {
        val root = JSONObject(text)
        return ProfilePage(
            handle = root.getString("handle"),
            avatar = root.getString("avatar"),
            stats = root.getJSONArray("stats").objects { stat ->
                ProfileStat(stat.getString("value"), stat.getString("label"))
            },
            tastes = root.getJSONArray("tastes").objects { taste ->
                ProfileTaste(taste.getString("label"), taste.getString("tone"))
            },
            filters = root.getJSONArray("filters").objects { filter ->
                ProfileFilter(
                    id = filter.getString("id"),
                    label = filter.getString("label"),
                    count = filter.optionalString("count"),
                )
            },
            entries = root.getJSONArray("entries").objects { entry ->
                ProfileEntry(
                    id = entry.getString("id"),
                    title = entry.getString("title"),
                    subtitle = entry.getString("subtitle"),
                    date = entry.getString("date"),
                    badge = entry.getString("badge"),
                    tone = entry.getString("tone"),
                    image = entry.getString("image"),
                    keywords = entry.getJSONArray("keywords").strings(),
                    saved = entry.getBoolean("saved"),
                )
            },
        )
    }
}

private inline fun <T> org.json.JSONArray.objects(read: (JSONObject) -> T): List<T> =
    List(length()) { index -> read(getJSONObject(index)) }

private fun org.json.JSONArray.strings(): List<String> =
    List(length()) { index -> getString(index) }

private fun JSONObject.optionalString(name: String): String? =
    if (isNull(name)) null else getString(name)
