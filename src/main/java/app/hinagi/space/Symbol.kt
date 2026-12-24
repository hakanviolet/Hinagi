/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import androidx.annotation.DrawableRes
import mozilla.components.ui.icons.R as iconsR

/** The drawn symbols a Space can wear. Any emoji works as well. */
enum class Symbol(@get:DrawableRes val icon: Int) {
    HOME(iconsR.drawable.mozac_ic_home_24),
    WORK(iconsR.drawable.mozac_ic_tool_24),
    READING(iconsR.drawable.mozac_ic_reading_list_24),
    IDEAS(iconsR.drawable.mozac_ic_lightbulb_24),
    LAB(iconsR.drawable.mozac_ic_experiments_24),
    SPARK(iconsR.drawable.mozac_ic_sparkle_24),
    SUN(iconsR.drawable.mozac_ic_sun_24),
    NIGHT(iconsR.drawable.mozac_ic_night_mode_24),
    CLOUD(iconsR.drawable.mozac_ic_cloud_24),
    LIGHTNING(iconsR.drawable.mozac_ic_lightning_24),
    WORLD(iconsR.drawable.mozac_ic_globe_24),
    PLACE(iconsR.drawable.mozac_ic_location_24),
    PEOPLE(iconsR.drawable.mozac_ic_avatar_circle_24),
    MONEY(iconsR.drawable.mozac_ic_credit_card_24),
    MUSIC(iconsR.drawable.mozac_ic_audio_24),
    PICTURES(iconsR.drawable.mozac_ic_image_24),
    CAMERA(iconsR.drawable.mozac_ic_camera_24),
    NEWS(iconsR.drawable.mozac_ic_newsfeed_24),
    SPORT(iconsR.drawable.mozac_ic_soccer_ball_24),
    SPEED(iconsR.drawable.mozac_ic_racing_24),
    FOLDER(iconsR.drawable.mozac_ic_folder_24),
    COLLECTION(iconsR.drawable.mozac_ic_collection_24),
    NOTES(iconsR.drawable.mozac_ic_edit_24),
    COLORS(iconsR.drawable.mozac_ic_themes_24),
    ;

    companion object {
        fun find(name: String) = entries.firstOrNull { it.name == name }
    }
}
