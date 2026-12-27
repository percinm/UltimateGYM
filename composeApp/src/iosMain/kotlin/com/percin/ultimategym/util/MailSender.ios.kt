package com.percin.ultimategym.util

import platform.Foundation.NSURL
import platform.UIKit.UIApplication

actual fun sendFeedbackMail(body: String): Boolean {
    val encoded = body
        .replace(" ", "%20")
        .replace("\n", "%0A")
        .replace(":", "%3A")
    val urlStr = "mailto:$FEEDBACK_EMAIL" +
            "?subject=UltimateGYM%20Feedback" +
            "&body=$encoded"
    val url = NSURL.URLWithString(urlStr) ?: return false
    return UIApplication.sharedApplication.openURL(url)
}