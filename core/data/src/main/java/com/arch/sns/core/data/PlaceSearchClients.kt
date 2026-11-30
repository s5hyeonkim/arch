package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.PlaceSearch
import com.arch.sns.core.domain.composer.PlaceSearchResult
import com.arch.sns.core.domain.model.FieldValue
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** 서버 모드: 함수 searchPlace가 카카오를 대신 부른다(api.md). */
class CallablePlaceSearch(private val functions: FirebaseFunctions) : PlaceSearch {
    override suspend fun search(query: String, x: Double?, y: Double?, page: Int): PlaceSearchResult = try {
        val data = buildMap<String, Any> {
            put("query", query)
            put("page", page)
            if (x != null && y != null) {
                put("x", x)
                put("y", y)
            }
        }
        val raw = functions.getHttpsCallable("searchPlace").call(data).await().data as? Map<*, *>
        val places = (raw?.get("places") as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.toPlace() }
        PlaceSearchResult.Found(places, hasMore = raw?.get("hasMore") == true)
    } catch (e: FirebaseFunctionsException) {
        val reason = (e.details as? Map<*, *>)?.get("reason") as? String
        PlaceSearchResult.Failed(reason ?: "place_unavailable")
    } catch (e: Exception) {
        PlaceSearchResult.Failed("place_unavailable")
    }

    override suspend fun staticMap(markers: List<Pair<Double, Double>>, width: Int, height: Int): ByteArray? = try {
        val data = mapOf(
            "markers" to markers.take(5).map { (x, y) -> mapOf("x" to x, "y" to y) },
            "width" to width,
            "height" to height,
        )
        val raw = functions.getHttpsCallable("staticMap").call(data).await().data as? Map<*, *>
        (raw?.get("png") as? String)?.let { android.util.Base64.decode(it, android.util.Base64.DEFAULT) }
    } catch (e: Exception) {
        null
    }

    override suspend fun staticMapNumbered(markers: List<Pair<Double, Double>>, width: Int, height: Int): com.arch.sns.core.domain.composer.NumberedMap? = try {
        val data = mapOf(
            "markers" to markers.take(5).map { (x, y) -> mapOf("x" to x, "y" to y) },
            "width" to width,
            "height" to height,
            "numbered" to true,
        )
        val raw = functions.getHttpsCallable("staticMap").call(data).await().data as? Map<*, *>
        val png = (raw?.get("png") as? String)?.let { android.util.Base64.decode(it, android.util.Base64.DEFAULT) }
        val pins = (raw?.get("pins") as? List<*>).orEmpty().mapNotNull { p ->
            val m = p as? Map<*, *> ?: return@mapNotNull null
            val x = (m["x"] as? Number)?.toFloat() ?: return@mapNotNull null
            val y = (m["y"] as? Number)?.toFloat() ?: return@mapNotNull null
            x to y
        }
        // 예전 서버(핀 자리 없음)면 null → 앱은 숫자 없는 지도로.
        if (png == null || pins.size != markers.take(5).size) null else com.arch.sns.core.domain.composer.NumberedMap(png, pins)
    } catch (e: Exception) {
        null
    }

    private fun Map<*, *>.toPlace(): FieldValue.Place? {
        val id = this["id"] as? String ?: return null
        val name = this["name"] as? String ?: return null
        return FieldValue.Place(
            name = name,
            kakaoId = id,
            address = (this["address"] as? String)?.ifBlank { null },
            area = (this["area"] as? String)?.ifBlank { null },
            x = (this["x"] as? Number)?.toDouble(),
            y = (this["y"] as? Number)?.toDouble(),
            category = (this["category"] as? String)?.ifBlank { null },
        )
    }
}

/**
 * 개발 모드(local): 앱이 카카오 "키워드로 장소 검색"을 직접 부른다. 키는 local.properties의 kakao.restKey.
 * 배포에 쓰지 않는다(키가 앱 안에 들어가므로).
 */
class KakaoRestPlaceSearch(private val restKey: String) : PlaceSearch {
    override suspend fun search(query: String, x: Double?, y: Double?, page: Int): PlaceSearchResult = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.codePointCount(0, q.length) !in 2..40) return@withContext PlaceSearchResult.Failed("place_query_invalid")
        val params = buildString {
            append("query=").append(URLEncoder.encode(q, "UTF-8"))
            append("&page=").append(page.coerceIn(1, 45)).append("&size=15")
            if (x != null && y != null) append("&x=").append(x).append("&y=").append(y).append("&sort=distance")
        }
        val connection = runCatching {
            (URL("https://dapi.kakao.com/v2/local/search/keyword.json?$params").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "KakaoAK $restKey")
                connectTimeout = 5000
                readTimeout = 5000
            }
        }.getOrNull() ?: return@withContext PlaceSearchResult.Failed("place_unavailable")
        try {
            val code = connection.responseCode
            if (code == 429) return@withContext PlaceSearchResult.Failed("place_quota")
            if (code !in 200..299) return@withContext PlaceSearchResult.Failed("place_unavailable")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val docs = json.optJSONArray("documents")
            val places = (0 until (docs?.length() ?: 0)).mapNotNull { i ->
                val d = docs!!.optJSONObject(i) ?: return@mapNotNull null
                val id = d.optString("id").ifBlank { return@mapNotNull null }
                val road = d.optString("road_address_name")
                val jibun = d.optString("address_name")
                FieldValue.Place(
                    name = d.optString("place_name").ifBlank { return@mapNotNull null },
                    kakaoId = id,
                    address = road.ifBlank { jibun }.ifBlank { null },
                    area = areaOf(jibun.ifBlank { road }).ifBlank { null },
                    x = d.optString("x").toDoubleOrNull(),
                    y = d.optString("y").toDoubleOrNull(),
                    category = d.optString("category_name").ifBlank { null },
                )
            }
            val isEnd = json.optJSONObject("meta")?.optBoolean("is_end", true) ?: true
            PlaceSearchResult.Found(places, hasMore = !isEnd)
        } catch (e: Exception) {
            PlaceSearchResult.Failed("place_unavailable")
        } finally {
            connection.disconnect()
        }
    }
}

/** 주소에서 번지를 뺀 시·구·동(서버 place.ts의 areaOf와 같음). */
internal fun areaOf(address: String): String =
    address.split(Regex("\\s+")).filter { it.isNotBlank() && !Regex("^(산)?\\d").containsMatchIn(it) }.take(4).joinToString(" ")
