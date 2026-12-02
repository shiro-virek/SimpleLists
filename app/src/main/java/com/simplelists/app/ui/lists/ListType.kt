package com.simplelists.app.ui.lists

import android.app.SearchManager
import android.content.Intent
import android.net.Uri

enum class ListType(val label: String) {
    Music("Música"),
    General("General"),
    Youtuber("Youtuber"),
    Book("Libro"),
    Movie("Película"),
    Series("Serie"),
    Anime("Anime"),
    Manga("Manga"),
    Actor("Actor/actress"),
    Knowledge("Knowledge"),
    Shopping("Compra");

    fun searchIntents(query: String): List<Intent> {
        val encoded = Uri.encode(query)
        return when (this) {
            Music -> listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:$encoded"))
                    .setPackage("com.spotify.music"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/search/$encoded"))
            )
            General -> listOf(
                Intent(Intent.ACTION_WEB_SEARCH).apply {
                    setPackage("com.google.android.googlequicksearchbox")
                    putExtra(SearchManager.QUERY, query)
                },
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded"))
            )
            Youtuber -> listOf(
                Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra(SearchManager.QUERY, query)
                },
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                )
            )
            Book -> listOf(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.goodreads.com/search?q=$encoded")
                ).setPackage("com.goodreads"),
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.goodreads.com/search?q=$encoded")
                )
            )
            Movie, Series, Actor -> listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("imdb:///find?q=$encoded"))
                    .setPackage("com.imdb.mobile"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.imdb.com/find/?q=$encoded"))
            )
            Anime -> listOf(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.anime-planet.com/anime/all?name=$encoded")
                )
            )
            Manga -> listOf(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.anime-planet.com/manga/all?name=$encoded")
                )
            )
            Knowledge -> listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("wikipedia://search?q=$encoded"))
                    .setPackage("org.wikipedia"),
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://es.wikipedia.org/w/index.php?search=$encoded")
                )
            )
            Shopping -> listOf(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.mercadolibre.com.ar/jm/search?as_word=$encoded")
                ).setPackage("com.mercadolibre"),
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.mercadolibre.com.ar/jm/search?as_word=$encoded")
                )
            )
        }
    }

    companion object {
        fun fromStorage(value: String?): ListType? = entries.firstOrNull { it.name == value }
    }
}
