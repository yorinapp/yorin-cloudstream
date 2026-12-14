package app.yorin.cloudstream.stremio

import com.lagradost.cloudstream3.TvType

/** Stremio's content types as the add-on declares them. */
object StremioTypes {
    const val MOVIE = "movie"
    const val SERIES = "series"
    const val TV = "tv"

    fun of(type: TvType?): String = when (type) {
        TvType.TvSeries, TvType.Cartoon, TvType.Anime, TvType.OVA, TvType.AsianDrama,
        TvType.Podcast, TvType.AudioBook, TvType.Music -> SERIES
        TvType.Live -> TV
        else -> MOVIE
    }
}
