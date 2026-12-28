package com.kitsumed.shizucallrecorder.services.recording.auto

/** FORK: recognizes Umingle in the text of a browser's address bar. */
object UmingleAddress {
    // The site itself or a subdomain, as a word of its own: Firefox may put the page's title before the address and a
    // hint after it. "umingle.com.example.org" is another site.
    private val address = Regex("""(?:^|\s)(?:https?://)?(?:[\w-]+\.)*umingle\.com(?![\w-])(?!\.\w)""", RegexOption.IGNORE_CASE)

    fun matches(text: CharSequence?): Boolean = text != null && address.containsMatchIn(text)
}
