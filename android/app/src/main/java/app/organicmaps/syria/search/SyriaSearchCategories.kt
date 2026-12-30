package app.organicmaps.syria.search

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.os.ConfigurationCompat
import app.organicmaps.R
import app.organicmaps.sdk.search.DisplayedCategories

/** A category to search: [query] is a name the engine knows for it in `data/categories.txt`. */
data class SyriaCategory(val label: String, @DrawableRes val icon: Int, val query: String)

object SyriaSearchCategories {
    private class Chip(@StringRes val label: Int, @DrawableRes val icon: Int, @StringRes val query: Int = label)

    // The ones most used in Syria first. Each query is a synonym of the type in the app's language, checked in
    // data/categories.txt: fuel وقود, bakery مخبز, pharmacy صيدلية, hospital مستشفى, restaurant مطعم, ATM صراف آلي,
    // money exchange صرف عملات, mosque مسجد, hotel فندق, car repair محل صيانة السيارات.
    private val CHIPS = listOf(
        Chip(R.string.category_fuel, R.drawable.ic_category_fuel),
        Chip(R.string.syria_category_bakery, R.drawable.ic_category_food),
        Chip(R.string.category_pharmacy, R.drawable.ic_category_pharmacy),
        Chip(R.string.category_hospital, R.drawable.ic_category_hospital),
        Chip(R.string.syria_category_restaurant, R.drawable.ic_category_eat, R.string.syria_category_restaurant_query),
        Chip(R.string.category_atm, R.drawable.ic_category_atm),
        Chip(R.string.syria_category_exchange, R.drawable.ic_category_bank, R.string.syria_category_exchange_query),
        Chip(R.string.syria_category_mosque, R.drawable.ic_syria_category_mosque),
        Chip(R.string.category_hotel, R.drawable.ic_category_hotel),
        Chip(
            R.string.syria_category_car_repair,
            R.drawable.ic_syria_category_car_repair,
            R.string.syria_category_car_repair_query,
        ),
    )

    /** The chips under the box on the map. */
    fun chips(context: Context): List<SyriaCategory> =
        CHIPS.map { SyriaCategory(context.getString(it.label), it.icon, context.getString(it.query)) }

    /** Organic Maps' full grid of categories (`DisplayedCategories`), for "More" and the empty search screen. */
    @SuppressLint("DiscouragedApi")
    fun all(context: Context): List<SyriaCategory> {
        val resources = context.resources
        return DisplayedCategories.nativeGetKeys().mapNotNull { key ->
            val label = resources.getIdentifier(key, "string", context.packageName)
            val icon = resources.getIdentifier("ic_$key", "drawable", context.packageName)
            if (label == 0 || icon == 0) return@mapNotNull null
            val text = context.getString(label)
            SyriaCategory(text, icon, text)
        }
    }

    /** The language of the app's strings: the engine matches category names in it and in English. */
    fun locale(context: Context): String =
        ConfigurationCompat.getLocales(context.resources.configuration)[0]?.language ?: "en"
}
