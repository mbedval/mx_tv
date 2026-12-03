package com.bindsol.mxtv.data

import com.google.gson.annotations.SerializedName

data class TelevisionConfig(
    @SerializedName("version")
    val version: Int = 0,
    @SerializedName("categories")
    val categories: List<Category> = emptyList()
)

data class Category(
    @SerializedName("id")
    val id: String = "",
    @SerializedName("name")
    val name: String = "",
    @SerializedName("channels")
    val channels: List<Channel> = emptyList()
)

data class Channel(
    @SerializedName("name")
    val name: String = "",
    @SerializedName("url")
    val url: String = "",
    @SerializedName("dir")
    val dir: String? = null,
    @SerializedName("logo")
    val logo: String? = null
)
