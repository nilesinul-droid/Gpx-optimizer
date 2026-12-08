package com.example.domain

import com.example.model.LatLon
import com.example.model.Waypoint
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs

object GpxAndFeedParsers {

    val SAMPLE_ROUTE_TEXT = listOf(
        "53.3498, -6.2603",
        "53.34985, -6.26025",
        "53.3530, -6.2580",
        "53.3565, -6.2550",
        "53.3600, -6.2520",
        "53.3470, -6.2640",
        "53.3440, -6.2680",
        "53.3410, -6.2720",
        "53.3510, -6.2490",
        "53.3525, -6.2410",
        "53.3540, -6.2320",
        "53.3950, -6.1900",
        "53.3954, -6.1895"
    ).joinToString("\n")

    val SAMPLE_FEED_TEXT = listOf(
        "✨ Spinda #3 (5 Great Curveballs) | 53.3498, -6.2603 | Dublin",
        "🎁 Rare Candy x3 -> https://maps.google.com/?q=53.3528,-6.2575",
        "🔥 100% Dratini Lv35 | 53.3562, -6.2542",
        "⭐ Stardust x1500 | 53.3472, -6.2638",
        "⚡ Mega Energy | 53.3445, -6.2675",
        "✨ Shiny Check: Aerodactyl | 53.3512, -6.2495",
        "🎁 Rare Candy x3 | 53.3532, -6.2412",
        "🔥 100% Larvitar (Tokyo) | 35.6895, 139.6917",
        "✨ Spinda #3 (NYC) | 40.7580, -73.9855"
    ).joinToString("\n")

    fun isValidLatLon(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lon.isFinite() && abs(lat) <= 90.0 && abs(lon) <= 180.0

    fun parseLocationQuery(str: String?): LatLon? {
        val s = str?.trim().orEmpty()
        if (s.isEmpty()) return null
        val pogo = Regex("""pogomap\.info/location/([-+]?\d+[.,]\d+)/([-+]?\d+[.,]\d+)""", RegexOption.IGNORE_CASE).find(s)
        if (pogo != null) {
            val lat = pogo.groupValues[1].replace(',', '.').toDoubleOrNull()
            val lon = pogo.groupValues[2].replace(',', '.').toDoubleOrNull()
            if (lat != null && lon != null && isValidLatLon(lat, lon)) return LatLon(lat, lon)
        }
        val gmap = Regex("""@([-+]?\d+\.\d+),([-+]?\d+\.\d+)""").find(s)
        if (gmap != null) {
            val lat = gmap.groupValues[1].toDoubleOrNull()
            val lon = gmap.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && isValidLatLon(lat, lon)) return LatLon(lat, lon)
        }
        val parts = s.replace(Regex("""[()\[\]]"""), "").trim().split(Regex("""[\s,;]+"""))
        val numRegex = Regex("""^[-+]?\d+(\.\d+)?$""")
        if (parts.size >= 2 && numRegex.matches(parts[0]) && numRegex.matches(parts[1])) {
            val lat = parts[0].toDoubleOrNull()
            val lon = parts[1].toDoubleOrNull()
            if (lat != null && lon != null && isValidLatLon(lat, lon)) return LatLon(lat, lon)
        }
        return null
    }

    data class ParseResult(
        val points: List<Waypoint>,
        val sourceTag: String
    )

    fun parseInput(text: String): ParseResult? {
        val clean = text.trimStart('\uFEFF')
        val dom = extractGpxWithDom(clean)
        if (dom.points.isNotEmpty()) return dom

        val tagCandidates = listOf(
            "<rtept>" to extractPointsByTag(clean, "rtept"),
            "<trkpt>" to extractPointsByTag(clean, "trkpt"),
            "<wpt>" to extractPointsByTag(clean, "wpt")
        ).sortedByDescending { it.second.size }
        if (tagCandidates.first().second.isNotEmpty()) {
            return ParseResult(tagCandidates.first().second, tagCandidates.first().first)
        }

        val feedPts = parseFeedText(clean)
        if (feedPts.isNotEmpty()) {
            return ParseResult(feedPts, "coords/feed")
        }
        return null
    }

    fun extractGpxWithDom(text: String): ParseResult {
        val clean = text.trimStart('\uFEFF').trim()
        if (!clean.startsWith("<")) return ParseResult(emptyList(), "")
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(clean)))
            val candidates = listOf(
                "<rtept>" to doc.getElementsByTagNameNS("*", "rtept"),
                "<trkpt>" to doc.getElementsByTagNameNS("*", "trkpt"),
                "<wpt>" to doc.getElementsByTagNameNS("*", "wpt")
            ).map { (tag, nodes) ->
                if (nodes.length > 0) tag to nodes
                else tag to doc.getElementsByTagName(tag.removePrefix("<").removeSuffix(">"))
            }.sortedByDescending { it.second.length }

            val best = candidates.firstOrNull()
            if (best == null || best.second.length == 0) return ParseResult(emptyList(), "")

            fun childText(el: Element, local: String): String {
                val ns = el.getElementsByTagNameNS("*", local)
                if (ns.length > 0) return ns.item(0).textContent?.trim().orEmpty()
                val plain = el.getElementsByTagName(local)
                return if (plain.length > 0) plain.item(0).textContent?.trim().orEmpty() else ""
            }

            val pts = ArrayList<Waypoint>(best.second.length)
            for (i in 0 until best.second.length) {
                val el = best.second.item(i) as? Element ?: continue
                val lat = el.getAttribute("lat").toDoubleOrNull() ?: continue
                val lon = el.getAttribute("lon").toDoubleOrNull() ?: continue
                if (isValidLatLon(lat, lon)) {
                    val on = childText(el, "name")
                    val ele = childText(el, "ele").takeIf { it.isNotEmpty() }
                    val id = pts.size
                    pts.add(
                        Waypoint(
                            id = id,
                            lat = lat,
                            lon = lon,
                            name = on.ifEmpty { "WP$id" },
                            origName = on,
                            ele = ele
                        )
                    )
                }
            }
            ParseResult(pts, best.first)
        } catch (_: Exception) {
            ParseResult(emptyList(), "")
        }
    }

    private fun extractPointsByTag(text: String, tagName: String): List<Waypoint> {
        val pts = ArrayList<Waypoint>()
        val openTagRegex = Regex("""<$tagName\s+([^>]*)>""", RegexOption.IGNORE_CASE)
        val latRegex = Regex("""\blat\s*=\s*["']([-+0-9.eE]+)["']""", RegexOption.IGNORE_CASE)
        val lonRegex = Regex("""\blon\s*=\s*["']([-+0-9.eE]+)["']""", RegexOption.IGNORE_CASE)
        val nameRegex = Regex("""<name[^>]*>([\s\S]*?)</name>""", RegexOption.IGNORE_CASE)
        val eleRegex = Regex("""<ele[^>]*>\s*([-+0-9.]+)\s*</ele>""", RegexOption.IGNORE_CASE)
        val closeTag = "</$tagName>"

        for (m in openTagRegex.findAll(text)) {
            val attrs = m.groupValues[1]
            val lat = latRegex.find(attrs)?.groupValues?.get(1)?.toDoubleOrNull() ?: continue
            val lon = lonRegex.find(attrs)?.groupValues?.get(1)?.toDoubleOrNull() ?: continue
            if (!isValidLatLon(lat, lon)) continue

            var origName = ""
            var ele: String? = null
            if (!attrs.trimEnd().endsWith("/")) {
                val closeIdx = text.indexOf(closeTag, startIndex = m.range.last + 1, ignoreCase = true)
                if (closeIdx != -1) {
                    val inner = text.substring(m.range.last + 1, closeIdx)
                    val nm = nameRegex.find(inner)?.groupValues?.get(1)
                    if (nm != null) {
                        origName = nm.replace(Regex("""<!\[CDATA\[([\s\S]*?)]]>"""), "$1").trim()
                    }
                    ele = eleRegex.find(inner)?.groupValues?.get(1)?.trim()
                }
            }
            val id = pts.size
            pts.add(
                Waypoint(
                    id = id,
                    lat = lat,
                    lon = lon,
                    name = origName.ifEmpty { "WP$id" },
                    origName = origName,
                    ele = ele
                )
            )
        }
        return pts
    }

    fun cleanFeedLabel(raw: String): String {
        val noUrl = raw.replace(Regex("""https?://\S+""", RegexOption.IGNORE_CASE), " ")
        val noCoords = noUrl.replace(Regex("""[-+0-9.]+°?[NSWE]?""", RegexOption.IGNORE_CASE)) { m ->
            if (m.value.contains('.') && m.value.length > 5) " " else m.value
        }
        return noCoords
            .replace(Regex("""[|•→>]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim(':', ',', '-')
            .trim()
            .take(38)
            .trim()
    }

    fun extractFeedFromJson(text: String): List<Waypoint>? {
        val t = text.trim()
        if (!t.startsWith("{") && !t.startsWith("[")) return null
        val root = try {
            JSONTokener(t).nextValue()
        } catch (_: Exception) {
            return null
        }
        val out = ArrayList<Waypoint>()

        fun walk(node: Any?, pLbl: String) {
            when (node) {
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i), pLbl)
                    }
                }
                is JSONObject -> {
                    val props = node.optJSONObject("properties") ?: node
                    val rl = listOf("name", "title", "quest_reward", "reward", "quest", "pokemon_name", "pokemon", "label")
                        .firstNotNullOfOrNull { key ->
                            props.opt(key)?.takeIf { it != JSONObject.NULL }?.toString()?.takeIf { it.isNotBlank() }
                        } ?: pLbl

                    if (node.optString("type") == "Point") {
                        val coords = node.optJSONArray("coordinates")
                        if (coords != null && coords.length() >= 2) {
                            val lon = coords.optDouble(0, Double.NaN)
                            val lat = coords.optDouble(1, Double.NaN)
                            if (isValidLatLon(lat, lon) && !(lat == 0.0 && lon == 0.0)) {
                                val cleanName = rl.take(38).trim()
                                val id = out.size
                                out.add(
                                    Waypoint(
                                        id = id,
                                        lat = lat,
                                        lon = lon,
                                        name = cleanName.ifEmpty { "Feed$id" },
                                        origName = cleanName,
                                        rawText = rl
                                    )
                                )
                                return
                            }
                        }
                    }

                    val la = listOf("lat", "latitude").firstNotNullOfOrNull { k ->
                        if (node.has(k) && !node.isNull(k)) node.opt(k)?.toString()?.toDoubleOrNull() else null
                    }
                    val lo = listOf("lon", "lng", "longitude").firstNotNullOfOrNull { k ->
                        if (node.has(k) && !node.isNull(k)) node.opt(k)?.toString()?.toDoubleOrNull() else null
                    }
                    if (la != null && lo != null && isValidLatLon(la, lo) && !(la == 0.0 && lo == 0.0)) {
                        val cleanName = rl.take(38).trim()
                        val id = out.size
                        out.add(
                            Waypoint(
                                id = id,
                                lat = la,
                                lon = lo,
                                name = cleanName.ifEmpty { "Feed$id" },
                                origName = cleanName,
                                rawText = props.toString()
                            )
                        )
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = node.opt(k)
                        if (v is JSONObject || v is JSONArray) {
                            walk(v, rl)
                        }
                    }
                }
            }
        }

        walk(root, "")
        return out
    }

    fun parseFeedText(raw: String): List<Waypoint> {
        val clean = raw.trimStart('\uFEFF').trim()
        if (clean.isEmpty()) return emptyList()

        val jsonPts = extractFeedFromJson(clean)
        if (!jsonPts.isNullOrEmpty()) return jsonPts

        if (clean.startsWith("<") && !Regex("""<html|<!doctype html""", RegexOption.IGNORE_CASE).containsMatchIn(clean.take(200))) {
            val dom = extractGpxWithDom(clean)
            if (dom.points.isNotEmpty()) {
                return dom.points.map { it.copy(rawText = it.origName.ifEmpty { it.name }) }
            }
        }

        val coordRegex = Regex(
            """([-+]?(?:[1-8]?\d(?:\.\d{2,})|90(?:\.0{2,})))(?:\s*[,;/|]\s*|\s+)([-+]?(?:1[0-7]\d(?:\.\d{2,})|[1-9]?\d(?:\.\d{2,})|180(?:\.0{2,})))(?!\d)"""
        )
        val pureRegex = Regex("""^[-+0-9.,;\s()\[\]]+$""")
        val highPrecRegex = Regex("""\.\d{3,}""")

        val res = ArrayList<Waypoint>()
        for (line in clean.lineSequence()) {
            val tr = line.trim()
            if (tr.isEmpty()) continue
            val isPure = pureRegex.matches(tr)
            for (m in coordRegex.findAll(tr)) {
                val latStr = m.groupValues[1]
                val lonStr = m.groupValues[2]
                val isHighPrec = highPrecRegex.containsMatchIn(latStr) && highPrecRegex.containsMatchIn(lonStr)
                if (!isPure && !isHighPrec) continue
                val lat = latStr.toDoubleOrNull() ?: continue
                val lon = lonStr.toDoubleOrNull() ?: continue
                if (!isValidLatLon(lat, lon) || (lat == 0.0 && lon == 0.0)) continue

                val surrounding = tr.substring(0, m.range.first) + " " + tr.substring(m.range.last + 1)
                val lbl = cleanFeedLabel(surrounding)
                val id = res.size
                res.add(
                    Waypoint(
                        id = id,
                        lat = lat,
                        lon = lon,
                        name = lbl.ifEmpty { "Stop$id" },
                        origName = lbl.ifEmpty { "Stop$id" },
                        rawText = tr
                    )
                )
            }
        }
        return res
    }
}
