package com.kitsumed.shizucallrecorder.services.recording.auto

/** FORK: recognizes Umingle in the text of a browser's address bar. */
object UmingleAddress {
    const val SITE = "umingle.com"

    // The site itself or a subdomain, at the start of the text. "umingle.com.example.org" is another site.
    private val address = Regex("""^\s*(?:https?://)?(?:[\w-]+\.)*umingle\.com(?![\w-])(?!\.\w)""", RegexOption.IGNORE_CASE)

    fun matches(text: CharSequence?): Boolean = text != null && address.containsMatchIn(text)
}
