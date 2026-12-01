package com.example.data.remote

import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.ToJson
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

/**
 * Single Moshi configuration shared by the network layer and the catalog export used to
 * seed the backend, so both always agree on the JSON shape.
 */
object CatalogJson {
    private val localeAdapter = object : JsonAdapter<Locale>() {
        @FromJson
        override fun fromJson(reader: JsonReader): Locale? {
            if (reader.peek() == JsonReader.Token.NULL) return reader.nextNull()
            return Locale.forLanguageTag(reader.nextString())
        }

        @ToJson
        override fun toJson(writer: JsonWriter, value: Locale?) {
            if (value == null) writer.nullValue() else writer.value(value.toLanguageTag())
        }
    }

    val moshi: Moshi = Moshi.Builder()
        .add(Locale::class.java, localeAdapter)
        .add(KotlinJsonAdapterFactory())
        .build()

    val catalogAdapter: JsonAdapter<CatalogResponse> = moshi.adapter(CatalogResponse::class.java)
}
