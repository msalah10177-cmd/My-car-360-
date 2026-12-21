package com.aerodrive.headunit

internal fun useCompactAmbientLayout(widthDp: Int, displayFraction: Float, manual: Boolean): Boolean =
    manual || widthDp < 480 || displayFraction < 0.6f
