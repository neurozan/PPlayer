package io.github.pdjm.pplayer.data

import java.text.Normalizer

/** Channel name normalization, shared by search and guide matching. */
object Names {
    private val MARKS = Regex("\\p{Mn}+")

    /**
     * Country or language tag in front of a name: `PT: `, `FR | `, `|UK| `, `[ES] `, `(PT) `. Without
     * brackets only two letters count (country codes): `AXN | Movies` and `TVI: Reality` are
     * channel names, as is `SIC -`.
     */
    // `[|:]`, not `[:|]`: Android compiles regexes with ICU, where `[:` can start a property class
    private val PREFIX_TAG = Regex("""^\s*(\|[a-z]{2,3}\||[a-z]{2}\s*[|:]|\[[a-z]{2,3}]|\([a-z]{2,3}\))\s*""")

    /** Quality and codec tags that differ between the playlist and the guide. */
    private val QUALITY = Regex("""\b(uhd|fhd|hd|sd|hq|lq|4k|8k|hevc|h\.?26[45]|1080[pi]?|720p|2160p|50fps|60fps|backup|raw)\b""")

    /** Separators and punctuation; a `+` before a digit stays (`SIC +1` is the time-shifted channel). */
    private val NON_ALNUM = Regex("""\+(?!\d)|[^a-z0-9+]+""")

    /** Lower case, no accents: what search compares. */
    fun searchKey(name: String): String =
        MARKS.replace(Normalizer.normalize(name, Normalizer.Form.NFD), "").lowercase().trim()

    /**
     * Key used to pair a channel with a guide channel when ids differ: `PT: RTP 1 HD` and
     * `RTP1` both give `rtp1`; `SIC +1` gives `sic+1`, not `sic1`. Empty when nothing is left
     * (the pair is then never made).
     */
    fun matchKey(name: String): String {
        var text = searchKey(name)
        text = PREFIX_TAG.replace(text, "")
        text = QUALITY.replace(text, " ")
        return NON_ALNUM.replace(text, "")
    }
}
