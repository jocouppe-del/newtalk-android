/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.appearance

import androidx.annotation.DrawableRes
import com.nextcloud.talk.R

/**
 * Fonds d'écran fournis avec New Talk.
 *
 * Le motif NT est la signature de l'application ; les trois autres sont des
 * ambiances. Tous restent très sombres pour que le texte des messages reste
 * lisible, et sont dessinés avec un recadrage centré (ContentScale.Crop) donc
 * utilisables en portrait comme en paysage.
 */
enum class BuiltInWallpaper(
    val key: String,
    val label: String,
    @DrawableRes val resId: Int
) {
    NT_PATTERN("nt_pattern", "Motif NT", R.drawable.wall_nt),
    EMBER("ember", "Ruban de braise", R.drawable.wall_ember),
    PARTICLES("particles", "Particules", R.drawable.wall_particles),
    TOPOGRAPHY("topography", "Topographique", R.drawable.wall_topo);

    companion object {
        fun fromKey(key: String?): BuiltInWallpaper? = entries.firstOrNull { it.key == key }
    }
}
