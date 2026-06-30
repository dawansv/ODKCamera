package com.dawans.odkcamera.utils

class StringUtils {

    companion object {
        fun createPath(vararg segments: String?): String {
        // Usage:
        // val path = createPath("sdcard", "", "DCIM", "Camera", "", "photo.jpg")
            return segments
                .filterNotNull()
                .filter { it.isNotEmpty() } // Ignores empty string values ""
                .joinToString(separator = "/")
        }
    }

}