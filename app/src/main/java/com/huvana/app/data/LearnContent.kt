package com.huvana.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Data & pemuat konten Belajar: Fiqih, Iqra, dan Kisah Nabi. */

data class FiqhStep(val title: String, val detail: String)
data class FiqhTopic(val title: String, val intro: String, val steps: List<FiqhStep>, val note: String)
data class FiqhCategory(
    val id: String,
    val title: String,
    val subtitle: String,
    val topics: List<FiqhTopic>
)

data class IqraLetter(val arabic: String, val name: String, val latin: String)
data class IqraHarakah(val arabic: String, val name: String, val latin: String, val sound: String, val desc: String)
data class IqraStage(val title: String, val desc: String)
data class IqraWord(val arabic: String, val latin: String, val meaning: String)

data class IqraLessons(
    val letters: List<IqraLetter>,
    val harakat: List<IqraHarakah>,
    val stages: List<IqraStage>,
    val words: List<IqraWord>
)

data class ProphetStory(val name: String, val title: String, val story: String, val lesson: String)

object LearnRepository {

    @Volatile private var fiqhCache: List<FiqhCategory>? = null
    @Volatile private var iqraCache: IqraLessons? = null
    @Volatile private var storiesCache: List<ProphetStory>? = null

    private fun read(context: Context, path: String): String =
        context.assets.open(path).bufferedReader().use { it.readText() }

    fun fiqh(context: Context): List<FiqhCategory> = fiqhCache ?: synchronized(this) {
        fiqhCache ?: JSONArray(read(context, "content/fiqh_guides.json")).let { arr ->
            (0 until arr.length()).map { i ->
                val c = arr.getJSONObject(i)
                val topics = c.optJSONArray("topics")?.let { t ->
                    (0 until t.length()).map { j ->
                        val o = t.getJSONObject(j)
                        val steps = o.optJSONArray("steps")?.let { s ->
                            (0 until s.length()).map { k ->
                                val st = s.getJSONObject(k)
                                FiqhStep(st.optString("t"), st.optString("d"))
                            }
                        }.orEmpty()
                        FiqhTopic(o.optString("title"), o.optString("intro"), steps, o.optString("note"))
                    }
                }.orEmpty()
                FiqhCategory(c.optString("id"), c.optString("title"), c.optString("subtitle"), topics)
            }
        }.also { fiqhCache = it }
    }

    fun iqra(context: Context): IqraLessons = iqraCache ?: synchronized(this) {
        iqraCache ?: JSONObject(read(context, "content/iqra_lessons.json")).let { o ->
            val letters = o.optJSONArray("letters")?.let { a ->
                (0 until a.length()).map { i ->
                    val l = a.getJSONObject(i)
                    IqraLetter(l.optString("ar"), l.optString("name"), l.optString("latin"))
                }
            }.orEmpty()
            val harakat = o.optJSONArray("harakat")?.let { a ->
                (0 until a.length()).map { i ->
                    val h = a.getJSONObject(i)
                    IqraHarakah(
                        h.optString("ar"), h.optString("name"), h.optString("latin"),
                        h.optString("sound"), h.optString("desc")
                    )
                }
            }.orEmpty()
            val stages = o.optJSONArray("stages")?.let { a ->
                (0 until a.length()).map { i ->
                    val s = a.getJSONObject(i)
                    IqraStage(s.optString("title"), s.optString("desc"))
                }
            }.orEmpty()
            val words = o.optJSONArray("words")?.let { a ->
                (0 until a.length()).map { i ->
                    val w = a.getJSONObject(i)
                    IqraWord(w.optString("ar"), w.optString("latin"), w.optString("meaning"))
                }
            }.orEmpty()
            IqraLessons(letters, harakat, stages, words)
        }.also { iqraCache = it }
    }

    fun stories(context: Context): List<ProphetStory> = storiesCache ?: synchronized(this) {
        storiesCache ?: JSONArray(read(context, "content/prophets_stories.json")).let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ProphetStory(
                    o.optString("name"), o.optString("title"),
                    o.optString("story"), o.optString("lesson")
                )
            }
        }.also { storiesCache = it }
    }
}
