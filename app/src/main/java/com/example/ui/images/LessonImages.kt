package com.example.ui.images

import androidx.annotation.DrawableRes
import com.example.R

/**
 * Maps the stable `Lesson.imageKey` (sent by the backend) to a drawable of this build.
 * R.drawable IDs change between builds, so they must never travel over the network.
 * Unknown keys (e.g. a newer catalog on an older app) fall back to a generic NYC image.
 */
private val lessonImages: Map<String, Int> = mapOf(
    "img_lesson_cafe_1795700719389" to R.drawable.img_lesson_cafe_1795700719389,
    "img_lesson_hotel_1795700721728" to R.drawable.img_lesson_hotel_1795700721728,
    "img_nyc_avenue_1795706681354" to R.drawable.img_nyc_avenue_1795706681354
)

@DrawableRes
fun lessonImageRes(imageKey: String): Int =
    lessonImages[imageKey] ?: R.drawable.img_nyc_avenue_1795706681354
