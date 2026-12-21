package com.aerodrive.headunit

class SceneVisibility {
    var windowVisible = false
    var reverseActive = false

    fun shouldRender(): Boolean = windowVisible && !reverseActive
}
