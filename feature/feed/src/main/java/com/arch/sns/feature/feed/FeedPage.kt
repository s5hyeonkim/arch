package com.arch.sns.feature.feed

import android.content.res.AssetManager
import androidx.annotation.DrawableRes
import com.arch.sns.core.designsystem.PhotoFrame
import org.json.JSONObject

data class FeedPage(
    val storyLabel: String,
    val stories: List<FeedStory>,
    val authors: List<FeedAuthor>,
    val articles: List<FeedArticle>,
)

data class FeedStory(
    val id: String,
    val label: String,
    val image: String,
    val mine: Boolean,
    val serif: Boolean,
)

data class FeedAuthor(
    val id: String,
    val handle: String,
    val role: String,
    val time: String,
    val avatar: String,
    val following: Boolean,
)

data class FeedProof(
    val handles: List<String>,
    val middle: String,
    val count: String,
    val ending: String,
)

data class FeedComment(
    val handle: String,
    val body: String,
    val more: String,
)

data class FeedArticle(
    val id: String,
    val authorId: String,
    val likes: Int,
    val comments: Int,
    val shares: Int,
    val showDivider: Boolean,
    val proof: FeedProof,
    val comment: FeedComment,
    val layout: String,
    val wine: WineCopy? = null,
    val objet: ObjectCopy? = null,
    val ritual: RitualCopy? = null,
)

data class LabeledValue(
    val label: String,
    val value: String,
    val emphasis: Boolean = false,
)

data class TagGroup(
    val label: String,
    val tags: List<String>,
)

data class WineCopy(
    val title: String,
    val deck: String,
    val image: String,
    val imageDescription: String,
    val palette: String,
    val text: String,
    val keyword: String,
    val archive: String,
    val bottle: String,
    val rows: List<LabeledValue>,
    val score: String,
    val scoreNote: String,
    val senses: List<TagGroup>,
    val pairing: String,
    val recipeLabel: String,
    val recipeArchive: String,
    val recipeTitle: String,
    val recipeMeta: List<String>,
    val recipeScore: String,
    val recipeScoreNote: String,
    val recipeText: String,
    val ingredientsLabel: String,
    val ingredients: List<String>,
)

data class SpecCardCopy(
    val label: String,
    val value: String,
    val detail: String,
)

data class ObjectCopy(
    val title: String,
    val deck: String,
    val image: String,
    val imageDescription: String,
    val captionTitle: String,
    val captionMeta: String,
    val price: String,
    val text: String,
    val keyword: String,
    val name: String,
    val archive: String,
    val cards: List<SpecCardCopy>,
    val materialLabel: String,
    val tags: List<String>,
)

data class RitualCopy(
    val title: String,
    val deck: String,
    val image: String,
    val imageDescription: String,
    val track: String,
    val trackMeta: String,
    val text: String,
    val keyword: String,
    val name: String,
    val archive: String,
    val sensesLabel: String,
    val tags: List<String>,
    val metrics: List<LabeledValue>,
)

object FeedJson {
    fun load(assets: AssetManager): FeedPage =
        decode(assets.open("feed/magazine.json").bufferedReader().use { it.readText() })

    fun decode(text: String): FeedPage {
        val root = JSONObject(text)
        return FeedPage(
            storyLabel = root.getString("storyLabel"),
            stories = root.getJSONArray("stories").objects { story ->
                FeedStory(
                    id = story.getString("id"),
                    label = story.getString("label"),
                    image = story.getString("image"),
                    mine = story.getBoolean("mine"),
                    serif = story.getBoolean("serif"),
                )
            },
            authors = root.getJSONArray("authors").objects { author ->
                FeedAuthor(
                    id = author.getString("id"),
                    handle = author.getString("handle"),
                    role = author.getString("role"),
                    time = author.getString("time"),
                    avatar = author.getString("avatar"),
                    following = author.getBoolean("following"),
                )
            },
            articles = root.getJSONArray("articles").objects { article ->
                val layout = article.getString("layout")
                val body = article.getJSONObject("body")
                FeedArticle(
                    id = article.getString("id"),
                    authorId = article.getString("authorId"),
                    likes = article.getInt("likes"),
                    comments = article.getInt("comments"),
                    shares = article.getInt("shares"),
                    showDivider = article.getBoolean("showDivider"),
                    proof = article.getJSONObject("proof").let { proof ->
                        FeedProof(
                            handles = proof.getJSONArray("handles").strings(),
                            middle = proof.getString("middle"),
                            count = proof.getString("count"),
                            ending = proof.getString("ending"),
                        )
                    },
                    comment = article.getJSONObject("comment").let { comment ->
                        FeedComment(
                            handle = comment.getString("handle"),
                            body = comment.getString("body"),
                            more = comment.getString("more"),
                        )
                    },
                    layout = layout,
                    wine = if (layout == "wine") wine(body) else null,
                    objet = if (layout == "object") objet(body) else null,
                    ritual = if (layout == "ritual") ritual(body) else null,
                )
            },
        )
    }
}

@DrawableRes
internal fun feedImage(key: String): Int = when (key) {
    "julie" -> R.drawable.story_julie
    "wine" -> R.drawable.story_wine
    "atelier" -> R.drawable.story_atelier
    "ritual" -> R.drawable.story_ritual
    "atelier-profile" -> R.drawable.profile_atelier
    "yujin" -> R.drawable.profile_yujin
    else -> R.drawable.story_julie
}

internal fun storyFrame(id: String): PhotoFrame = when (id) {
    "julie" -> PhotoFrame(widthScale = 1.8351f, offsetX = -0.4176f)
    "yujin" -> PhotoFrame(widthScale = 1.7902f, offsetX = -0.3951f)
    else -> PhotoFrame(heightScale = 1.7902f, offsetY = -0.3951f)
}

internal fun authorFrame(id: String): PhotoFrame = when (id) {
    "atelier" -> PhotoFrame()
    "yujin" -> PhotoFrame(heightScale = 1.2427f, offsetY = -0.1214f)
    else -> PhotoFrame(heightScale = 1.7902f, offsetY = -0.3951f)
}

private fun wine(body: JSONObject) = WineCopy(
    title = body.getString("title"),
    deck = body.getString("deck"),
    image = body.getString("image"),
    imageDescription = body.getString("imageDescription"),
    palette = body.getString("palette"),
    text = body.getString("text"),
    keyword = body.getString("keyword"),
    archive = body.getString("archive"),
    bottle = body.getString("bottle"),
    rows = body.getJSONArray("rows").objects { row ->
        LabeledValue(row.getString("label"), row.getString("value"), row.getBoolean("emphasis"))
    },
    score = body.getString("score"),
    scoreNote = body.getString("scoreNote"),
    senses = body.getJSONArray("senses").objects { sense ->
        TagGroup(sense.getString("label"), sense.getJSONArray("tags").strings())
    },
    pairing = body.getString("pairing"),
    recipeLabel = body.getString("recipeLabel"),
    recipeArchive = body.getString("recipeArchive"),
    recipeTitle = body.getString("recipeTitle"),
    recipeMeta = body.getJSONArray("recipeMeta").strings(),
    recipeScore = body.getString("recipeScore"),
    recipeScoreNote = body.getString("recipeScoreNote"),
    recipeText = body.getString("recipeText"),
    ingredientsLabel = body.getString("ingredientsLabel"),
    ingredients = body.getJSONArray("ingredients").strings(),
)

private fun objet(body: JSONObject) = ObjectCopy(
    title = body.getString("title"),
    deck = body.getString("deck"),
    image = body.getString("image"),
    imageDescription = body.getString("imageDescription"),
    captionTitle = body.getString("captionTitle"),
    captionMeta = body.getString("captionMeta"),
    price = body.getString("price"),
    text = body.getString("text"),
    keyword = body.getString("keyword"),
    name = body.getString("name"),
    archive = body.getString("archive"),
    cards = body.getJSONArray("cards").objects { card ->
        SpecCardCopy(card.getString("label"), card.getString("value"), card.getString("detail"))
    },
    materialLabel = body.getString("materialLabel"),
    tags = body.getJSONArray("tags").strings(),
)

private fun ritual(body: JSONObject) = RitualCopy(
    title = body.getString("title"),
    deck = body.getString("deck"),
    image = body.getString("image"),
    imageDescription = body.getString("imageDescription"),
    track = body.getString("track"),
    trackMeta = body.getString("trackMeta"),
    text = body.getString("text"),
    keyword = body.getString("keyword"),
    name = body.getString("name"),
    archive = body.getString("archive"),
    sensesLabel = body.getString("sensesLabel"),
    tags = body.getJSONArray("tags").strings(),
    metrics = body.getJSONArray("metrics").objects { metric ->
        LabeledValue(metric.getString("label"), metric.getString("value"))
    },
)

private inline fun <T> org.json.JSONArray.objects(read: (JSONObject) -> T): List<T> =
    List(length()) { index -> read(getJSONObject(index)) }

private fun org.json.JSONArray.strings(): List<String> =
    List(length()) { index -> getString(index) }
