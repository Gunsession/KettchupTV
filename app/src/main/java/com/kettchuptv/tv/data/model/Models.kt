package com.kettchuptv.tv.data.model

import com.google.gson.annotations.SerializedName

data class Channel(
    @SerializedName("id") val id: String = "",
    @SerializedName("caption") val name: String = "",
    @SerializedName("caption_short") val shortName: String? = null,
    @SerializedName("icon_url") val iconUrl: String? = null,
    @SerializedName("streaming_url") val streamUrl: String? = null,
    @SerializedName("category") val category: String? = null,
)

data class Programme(
    @SerializedName("programme_id") val id: String = "",
    @SerializedName("progName") val title: String = "",
    @SerializedName("progDesc") val description: String? = null,
    @SerializedName("progStart_time") val start: String = "",
    @SerializedName("progStop_time") val stop: String = "",
    @SerializedName("category") val category: String? = null,
    @SerializedName(value = "channel_id", alternate = ["id"]) val channelId: String? = null,
)

data class VodCategory(
    @SerializedName("id") val id: String = "",
    @SerializedName("caption") val name: String = "",
    @SerializedName("poster_url") val posterUrl: String? = null,
) {
    /** "SVOD/Movies/Action (A - F)" -> "Action (A - F)". */
    val displayName get() = name.removePrefix("SVOD/").substringAfterLast('/').trim().ifBlank { name }
}

data class Movie(
    @SerializedName("id") val id: String = "",
    @SerializedName(value = "caption", alternate = ["name_short", "name_long"]) val title: String = "",
    @SerializedName("description") val description: String? = null,
    @SerializedName("genre") val genre: String? = null,
    @SerializedName("category") val category: String? = null,
    @SerializedName("year") val year: String? = null,
    @SerializedName("content_rating") val rating: String? = null,
    @SerializedName("poster_url") val posterUrl: String? = null,
    @SerializedName(value = "backdrop_url", alternate = ["landscape_poster_url", "wide_poster_url"]) val backdropUrl: String? = null,
    @SerializedName("is_series") val isSeries: String? = null,
    @SerializedName(value = "movie_url", alternate = ["vod_ott_url"]) val streamUrl: String? = null,
)

data class MenuItem(
    @SerializedName("menuItemName") val name: String = "",
)

data class Radio(
    @SerializedName("radio_id") val id: String = "",
    @SerializedName("radio_name_long") val name: String? = null,
    @SerializedName("radio_name_short") val shortName: String? = null,
    @SerializedName("radio_description") val description: String? = null,
    @SerializedName("radio_image") val image: String? = null,
    @SerializedName("radio_image_wide") val imageWide: String? = null,
    @SerializedName("radio_url") val streamUrl: String? = null,
    @SerializedName("radio_status") val status: String? = null,
    @SerializedName("radio_position") val position: String? = null,
) {
    val title get() = name ?: shortName ?: "Radio"
}

data class SportsEvent(
    @SerializedName("match_id") val id: String = "",
    @SerializedName("datetime") val datetime: String? = null,
    @SerializedName("match_status") val status: String? = null,
    @SerializedName("match_airing") val airing: String? = null,
    @SerializedName("match_stage") val stage: String? = null,
    @SerializedName("match_group") val group: String? = null,
    @SerializedName("match_stadium") val stadium: String? = null,
    @SerializedName("match_location") val location: String? = null,
    @SerializedName("match_poster") val poster: String? = null,
    @SerializedName("match_steraming_url") val streamUrl: String? = null, // sic: the API's spelling
    @SerializedName("match_team_a") val teamA: String? = null,
    @SerializedName("match_team_a_logo") val teamALogo: String? = null,
    @SerializedName("match_goals_team_a") val goalsA: String? = null,
    @SerializedName("match_team_b") val teamB: String? = null,
    @SerializedName("match_team_b_logo") val teamBLogo: String? = null,
    @SerializedName("match_goals_team_b") val goalsB: String? = null,
) {
    val isLive get() = status?.contains("live", true) == true || airing == "1" || airing.equals("true", true)
}

data class Episode(
    @SerializedName("id") val id: String = "",
    @SerializedName("caption") val title: String = "",
    @SerializedName("description") val description: String? = null,
    @SerializedName("icon_url") val image: String? = null,
    @SerializedName("vod_ott_url") val streamUrl: String? = null,
)

data class Season(
    @SerializedName("id") val id: String = "",
    @SerializedName("caption") val title: String = "",
    @SerializedName("image") val image: String? = null,
    @SerializedName("overview") val overview: String? = null,
    @SerializedName("episodes") val episodes: List<Episode>? = null,
)

data class Series(
    @SerializedName("id") val id: String = "",
    @SerializedName("name_long") val name: String? = null,
    @SerializedName("name_short") val shortName: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("image") val image: String? = null,
    @SerializedName("backdrop") val backdrop: String? = null,
    @SerializedName("seasons") val seasons: List<Season>? = null,
) {
    val title get() = name ?: shortName ?: ""
}
