package com.example.domain

import com.example.model.AuditResult
import com.example.model.AuditSeverity
import com.example.model.AuditTip
import com.example.model.ExportMode
import com.example.model.LatLon
import com.example.model.RouteStats
import com.example.model.TimeSummary
import com.example.model.Waypoint
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object GpxMathAndRouting {

    private val CD_CURVE = arrayOf(
        0.0 to 0.0,
        0.2 to 0.0,
        1.0 to 0.5,
        2.0 to 1.0,
        5.0 to 2.0,
        7.0 to 4.5,
        10.0 to 7.0,
        25.0 to 13.0,
        65.0 to 22.0,
        100.0 to 35.0,
        250.0 to 45.0,
        500.0 to 62.0,
        750.0 to 75.0,
        1000.0 to 95.0,
        1500.0 to 120.0
    )

    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = (lat2 - lat1) * PI / 180.0
        val dLon = (lon2 - lon1) * PI / 180.0
        val a = sin(dLat / 2.0).pow(2) +
            cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * sin(dLon / 2.0).pow(2)
        return r * 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
    }

    fun estimateCooldownExact(km: Double): Double {
        if (km <= 0.2) return 0.0
        for (i in 1 until CD_CURVE.size) {
            val (d0, t0) = CD_CURVE[i - 1]
            val (d1, t1) = CD_CURVE[i]
            if (km <= d1) {
                return t0 + ((km - d0) / (d1 - d0)) * (t1 - t0)
            }
        }
        return 120.0
    }

    fun cooldownToMaxKm(min: Double): Double {
        if (min <= 0.0) return 0.2
        if (min >= 120.0) return Double.POSITIVE_INFINITY
        for (i in 2 until CD_CURVE.size) {
            val (d0, t0) = CD_CURVE[i - 1]
            val (d1, t1) = CD_CURVE[i]
            if (min <= t1) {
                return d0 + ((min - t0) / (t1 - t0)) * (d1 - d0)
            }
        }
        return Double.POSITIVE_INFINITY
    }

    fun formatWait(min: Double): String {
        if (min <= 0.01) return "0s"
        if (min < 1.0) return "${(min * 60.0).roundToInt()}s"
        if (min >= 60.0) {
            val h = floor(min / 60.0).toInt()
            val m = (min % 60.0).roundToInt()
            return if (m > 0) "${h}h ${m}m" else "${h}h"
        }
        return if (kotlin.math.abs(min - min.roundToInt()) < 0.05) {
            "${min.roundToInt()}m"
        } else {
            String.format(Locale.US, "%.1fm", min)
        }
    }

    fun edgeTimeCost(km: Double): Double = estimateCooldownExact(km) + km * 0.4

    class DistMatrix(private val pts: List<Waypoint>) {
        private val n = pts.size
        private val useMatrix = n <= 850
        private val kmMat: FloatArray?
        private val costMat: FloatArray?
        private val cosLat: Double
        private val idToIndex: HashMap<Int, Int>?

        init {
            if (useMatrix && n > 0) {
                kmMat = FloatArray(n * n)
                costMat = FloatArray(n * n)
                val map = HashMap<Int, Int>(n * 2)
                for (i in 0 until n) {
                    map[pts[i].id] = i
                }
                idToIndex = map
                cosLat = 1.0
                for (i in 0 until n) {
                    val a = pts[i]
                    for (j in i + 1 until n) {
                        val b = pts[j]
                        val d = haversine(a.lat, a.lon, b.lat, b.lon).toFloat()
                        val c = edgeTimeCost(d.toDouble()).toFloat()
                        kmMat[i * n + j] = d
                        kmMat[j * n + i] = d
                        costMat[i * n + j] = c
                        costMat[j * n + i] = c
                    }
                }
            } else {
                kmMat = null
                costMat = null
                idToIndex = null
                val avgLat = if (n > 0) pts.sumOf { it.lat } / n else 0.0
                val c = cos(avgLat * PI / 180.0)
                cosLat = if (c == 0.0) 1.0 else c
            }
        }

        fun kmIdx(i: Int, j: Int): Double {
            if (i == j) return 0.0
            val mat = kmMat
            if (mat != null) return mat[i * n + j].toDouble()
            val a = pts[i]
            val b = pts[j]
            return hypot((b.lon - a.lon) * 111.32 * cosLat, (b.lat - a.lat) * 111.32)
        }

        fun costIdx(i: Int, j: Int): Double {
            if (i == j) return 0.0
            val mat = costMat
            if (mat != null) return mat[i * n + j].toDouble()
            return edgeTimeCost(kmIdx(i, j))
        }

        fun km(a: Waypoint, b: Waypoint): Double {
            val map = idToIndex
            val mat = kmMat
            if (map != null && mat != null) {
                val ia = map[a.id]
                val ib = map[b.id]
                if (ia != null && ib != null) return mat[ia * n + ib].toDouble()
            }
            return haversine(a.lat, a.lon, b.lat, b.lon)
        }

        fun cost(a: Waypoint, b: Waypoint): Double {
            val map = idToIndex
            val mat = costMat
            if (map != null && mat != null) {
                val ia = map[a.id]
                val ib = map[b.id]
                if (ia != null && ib != null) return mat[ia * n + ib].toDouble()
            }
            return edgeTimeCost(haversine(a.lat, a.lon, b.lat, b.lon))
        }
    }

    fun pathDistance(pts: List<Waypoint>): Double {
        var d = 0.0
        for (i in 1 until pts.size) {
            d += haversine(pts[i - 1].lat, pts[i - 1].lon, pts[i].lat, pts[i].lon)
        }
        return d
    }

    fun pathTimeSummary(pts: List<Waypoint>, speedKmh: Double): TimeSummary {
        var waitMin = 0.0
        var runMin = if (speedKmh == 0.0 && pts.isNotEmpty()) 0.05 else 0.0
        var totalCost = 0.0
        for (i in 1 until pts.size) {
            val d = haversine(pts[i - 1].lat, pts[i - 1].lon, pts[i].lat, pts[i].lon)
            val cd = estimateCooldownExact(d)
            waitMin += cd
            totalCost += edgeTimeCost(d)
            runMin += if (speedKmh == 0.0) {
                cd + 0.05
            } else {
                max((d / speedKmh) * 60.0, cd)
            }
        }
        return TimeSummary(waitMin = waitMin, runMin = runMin, totalCost = totalCost)
    }

    fun computeRouteStats(
        kept: List<Waypoint>,
        originalCount: Int,
        maxWaitMin: Double,
        speedKmh: Double
    ): RouteStats {
        var totalDist = 0.0
        var maxWaitSeen = 0.0
        var maxHopKm = 0.0
        var over = 0
        for (i in 1 until kept.size) {
            val d = haversine(kept[i - 1].lat, kept[i - 1].lon, kept[i].lat, kept[i].lon)
            val w = estimateCooldownExact(d)
            totalDist += d
            if (w > maxWaitSeen) maxWaitSeen = w
            if (d > maxHopKm) maxHopKm = d
            if (w > maxWaitMin + 0.02) over++
        }
        val ts = pathTimeSummary(kept, speedKmh)
        return RouteStats(
            keptCount = kept.size,
            originalCount = originalCount,
            distanceKm = totalDist,
            runMin = ts.runMin,
            waitMin = ts.waitMin,
            maxWaitSeenMin = maxWaitSeen,
            maxHopKm = maxHopKm,
            overCount = over,
            cutCount = max(0, originalCount - kept.size)
        )
    }

    private fun routeCost(pts: List<Waypoint>, dist: DistMatrix): Double {
        var c = 0.0
        for (i in 1 until pts.size) {
            c += dist.cost(pts[i - 1], pts[i])
        }
        return c
    }

    fun deduplicate(pts: List<Waypoint>, minMeters: Double = 15.0): List<Waypoint> {
        val out = ArrayList<Waypoint>(pts.size)
        val degLat = minMeters / 111000.0
        for (p in pts) {
            val cosL = max(0.1, cos(p.lat * PI / 180.0))
            val degLon = degLat / cosL
            var dup = false
            for (i in out.size - 1 downTo 0) {
                val e = out[i]
                if (kotlin.math.abs(e.lat - p.lat) <= degLat &&
                    kotlin.math.abs(e.lon - p.lon) <= degLon &&
                    haversine(e.lat, e.lon, p.lat, p.lon) * 1000.0 < minMeters
                ) {
                    dup = true
                    break
                }
            }
            if (!dup) out.add(p)
        }
        return out
    }

    private fun twoOpt(
        route: List<Waypoint>,
        dist: DistMatrix,
        maxEdgeKm: Double = Double.POSITIVE_INFINITY,
        lockStart: Boolean = false
    ): List<Waypoint> {
        if (route.size <= 3) return route.toList()
        val out = route.toMutableList()
        var improved = true
        var passes = 0
        val startI = if (lockStart) 1 else 0
        val maxPasses = if (out.size > 600) 30 else 60
        while (improved && passes < maxPasses) {
            improved = false
            passes++
            for (i in startI until out.size - 1) {
                val kLimit = if (i == 0) out.size - 1 else out.size
                for (k in i + 1 until kLimit) {
                    val hp = i > 0
                    val hn = k < out.size - 1
                    val c1 = (if (hp) dist.cost(out[i - 1], out[i]) else 0.0) +
                        (if (hn) dist.cost(out[k], out[k + 1]) else 0.0)
                    val c2 = (if (hp) dist.cost(out[i - 1], out[k]) else 0.0) +
                        (if (hn) dist.cost(out[i], out[k + 1]) else 0.0)
                    if (c2 < c1 - 0.0002) {
                        if (maxEdgeKm.isFinite()) {
                            if (hp && dist.km(out[i - 1], out[k]) > maxEdgeKm) continue
                            if (hn && dist.km(out[i], out[k + 1]) > maxEdgeKm) continue
                        }
                        var l = i
                        var r = k
                        while (l < r) {
                            val tmp = out[l]
                            out[l] = out[r]
                            out[r] = tmp
                            l++
                            r--
                        }
                        improved = true
                    }
                }
            }
        }
        return out
    }

    private fun orOpt(
        route: List<Waypoint>,
        dist: DistMatrix,
        lockStart: Boolean,
        maxEdgeKm: Double = Double.POSITIVE_INFINITY
    ): List<Waypoint> {
        if (route.size < 4 || route.size > 300) return route.toList()
        val out = route.toMutableList()
        val segLens = if (out.size <= 150) intArrayOf(1, 2, 3) else intArrayOf(1, 2)
        val minPos = if (lockStart) 1 else 0
        for (segLen in segLens) {
            var improved = true
            var passes = 0
            while (improved && passes < 12) {
                improved = false
                passes++
                for (i in minPos..out.size - segLen) {
                    val n = out.size
                    val firstSeg = out[i]
                    val lastSeg = out[i + segLen - 1]
                    if (maxEdgeKm.isFinite() && i > 0 && i + segLen < n &&
                        dist.km(out[i - 1], out[i + segLen]) > maxEdgeKm
                    ) {
                        continue
                    }
                    val beforeRm = (if (i > 0) dist.cost(out[i - 1], firstSeg) else 0.0) +
                        (if (i + segLen < n) dist.cost(lastSeg, out[i + segLen]) else 0.0)
                    val afterRm = if (i > 0 && i + segLen < n) dist.cost(out[i - 1], out[i + segLen]) else 0.0
                    val saving = beforeRm - afterRm

                    var bestP = -1
                    var bestRev = false
                    var bestDelta = -0.0003
                    for (p in minPos..n) {
                        if (p in i..(i + segLen)) continue
                        val hp = p > 0
                        val hn = p < n
                        val prev = if (hp) out[p - 1] else null
                        val next = if (hn) out[p] else null
                        val bIns = if (hp && hn) dist.cost(prev!!, next!!) else 0.0

                        var okF = true
                        if (maxEdgeKm.isFinite()) {
                            if (hp && dist.km(prev!!, firstSeg) > maxEdgeKm) okF = false
                            if (okF && hn && dist.km(lastSeg, next!!) > maxEdgeKm) okF = false
                        }
                        if (okF) {
                            val d = ((if (hp) dist.cost(prev!!, firstSeg) else 0.0) +
                                (if (hn) dist.cost(lastSeg, next!!) else 0.0) - bIns) - saving
                            if (d < bestDelta) {
                                bestDelta = d
                                bestP = p
                                bestRev = false
                            }
                        }
                        if (segLen >= 2) {
                            var okR = true
                            if (maxEdgeKm.isFinite()) {
                                if (hp && dist.km(prev!!, lastSeg) > maxEdgeKm) okR = false
                                if (okR && hn && dist.km(firstSeg, next!!) > maxEdgeKm) okR = false
                            }
                            if (okR) {
                                val d = ((if (hp) dist.cost(prev!!, lastSeg) else 0.0) +
                                    (if (hn) dist.cost(firstSeg, next!!) else 0.0) - bIns) - saving
                                if (d < bestDelta) {
                                    bestDelta = d
                                    bestP = p
                                    bestRev = true
                                }
                            }
                        }
                    }
                    if (bestP != -1) {
                        val seg = out.subList(i, i + segLen).toMutableList()
                        out.subList(i, i + segLen).clear()
                        if (bestRev) seg.reverse()
                        val insertAt = if (bestP > i) bestP - segLen else bestP
                        out.addAll(insertAt, seg)
                        improved = true
                        break
                    }
                }
            }
        }
        return out
    }

    fun orderByCloseness(pts: List<Waypoint>, pin: LatLon?): List<Waypoint> {
        if (pts.size < 3) return pts.toList()
        val dist = DistMatrix(pts)
        val starts = when {
            pin != null -> {
                val r = pts.mapIndexed { idx, p -> idx to haversine(pin.lat, pin.lon, p.lat, p.lon) }
                    .sortedBy { it.second }
                val minD = r.first().second
                r.filterIndexed { i, x -> i == 0 || (i < 3 && x.second <= minD + 0.35) }
                    .map { it.first }
            }
            pts.size <= 40 -> pts.indices.toList()
            else -> {
                val maxS = if (pts.size > 900) 6 else 14
                val set = LinkedHashSet<Int>()
                val step = max(1, pts.size / maxS)
                var s = 0
                while (s < pts.size) {
                    set.add(s)
                    s += step
                }
                val cLat = pts.sumOf { it.lat } / pts.size
                val cLon = pts.sumOf { it.lon } / pts.size
                pts.mapIndexed { idx, p -> idx to haversine(cLat, cLon, p.lat, p.lon) }
                    .sortedByDescending { it.second }
                    .take(4)
                    .forEach { set.add(it.first) }
                set.toList()
            }
        }

        var bestRoute: List<Waypoint> = pts
        var bestScore = Double.POSITIVE_INFINITY
        for (s in starts) {
            val unv = ArrayList<Int>(pts.size - 1)
            for (i in pts.indices) if (i != s) unv.add(i)
            val rt = ArrayList<Waypoint>(pts.size)
            rt.add(pts[s])
            while (unv.isNotEmpty()) {
                val last = rt.last()
                var np = 0
                var mc = Double.POSITIVE_INFINITY
                for (i in unv.indices) {
                    val c = dist.cost(last, pts[unv[i]])
                    if (c < mc) {
                        mc = c
                        np = i
                    }
                }
                rt.add(pts[unv.removeAt(np)])
            }
            val sc = routeCost(rt, dist)
            if (sc < bestScore) {
                bestScore = sc
                bestRoute = rt
            }
        }
        val lockStart = pin != null
        var ref = twoOpt(bestRoute, dist, Double.POSITIVE_INFINITY, lockStart)
        ref = orOpt(ref, dist, lockStart, Double.POSITIVE_INFINITY)
        return twoOpt(ref, dist, Double.POSITIVE_INFINITY, lockStart)
    }

    private fun insertReachableLeftovers(
        route: List<Waypoint>,
        allPts: List<Waypoint>,
        maxJumpKm: Double,
        lockStart: Boolean,
        dist: DistMatrix
    ): List<Waypoint> {
        if (route.isEmpty()) return route
        val out = route.toMutableList()
        val inRt = out.mapTo(HashSet()) { it.id }
        var left = allPts.filter { it.id !in inRt }
        var added = true
        var passes = 0
        while (added && left.isNotEmpty() && passes < 4) {
            added = false
            passes++
            val next = ArrayList<Waypoint>()
            for (u in left) {
                var bp = -1
                var be = Double.POSITIVE_INFINITY
                if (!lockStart) {
                    val ds = dist.km(u, out[0])
                    if (ds <= maxJumpKm && dist.cost(u, out[0]) < be) {
                        be = dist.cost(u, out[0])
                        bp = 0
                    }
                }
                for (k in 0 until out.size - 1) {
                    val d1 = dist.km(out[k], u)
                    if (d1 > maxJumpKm) continue
                    val d2 = dist.km(u, out[k + 1])
                    if (d2 > maxJumpKm) continue
                    val ex = dist.cost(out[k], u) + dist.cost(u, out[k + 1]) - dist.cost(out[k], out[k + 1])
                    if (ex < be) {
                        be = ex
                        bp = k + 1
                    }
                }
                val de = dist.km(out.last(), u)
                if (de <= maxJumpKm && dist.cost(out.last(), u) < be) {
                    bp = out.size
                }
                if (bp != -1) {
                    out.add(bp, u)
                    added = true
                } else {
                    next.add(u)
                }
            }
            left = next
        }
        return out
    }

    private fun buildRouteUnderThreshold(
        pts: List<Waypoint>,
        maxJumpKm: Double,
        pin: LatLon?
    ): List<Waypoint> {
        if (pts.size <= 1) return pts.toList()
        val dist = DistMatrix(pts)
        val deg = IntArray(pts.size)
        for (i in pts.indices) {
            for (j in i + 1 until pts.size) {
                if (dist.kmIdx(i, j) <= maxJumpKm) {
                    deg[i]++
                    deg[j]++
                }
            }
        }
        val starts = when {
            pin != null -> {
                val r = pts.mapIndexed { idx, p -> idx to haversine(pin.lat, pin.lon, p.lat, p.lon) }
                    .sortedBy { it.second }
                val minD = r.first().second
                r.filterIndexed { i, x -> i == 0 || (i < 3 && x.second <= minD + 0.35) }
                    .map { it.first }
            }
            pts.size <= 45 -> pts.indices.toList()
            else -> {
                val maxS = if (pts.size > 900) 6 else 14
                val set = LinkedHashSet<Int>()
                val step = max(1, pts.size / maxS)
                var s = 0
                while (s < pts.size) {
                    set.add(s)
                    s += step
                }
                pts.indices
                    .filter { deg[it] > 0 }
                    .sortedBy { deg[it] }
                    .take(8)
                    .forEach { set.add(it) }
                set.toList()
            }
        }

        data class Candidate(val route: List<Waypoint>, val len: Int, val cost: Double)
        val cands = ArrayList<Candidate>(starts.size)
        for (s in starts) {
            val unv = ArrayList<Int>(pts.size - 1)
            for (i in pts.indices) if (i != s) unv.add(i)
            val rt = ArrayList<Waypoint>(pts.size)
            rt.add(pts[s])
            while (unv.isNotEmpty()) {
                val last = rt.last()
                var np = -1
                var mc = Double.POSITIVE_INFINITY
                for (i in unv.indices) {
                    val cand = pts[unv[i]]
                    if (dist.km(last, cand) <= maxJumpKm) {
                        val c = dist.cost(last, cand)
                        if (c < mc) {
                            mc = c
                            np = i
                        }
                    }
                }
                if (np == -1) break
                rt.add(pts[unv.removeAt(np)])
            }
            cands.add(Candidate(rt, rt.size, routeCost(rt, dist)))
        }
        if (cands.isEmpty()) return pts.take(1)
        cands.sortWith(compareByDescending<Candidate> { it.len }.thenBy { it.cost })

        val lockStart = pin != null
        var bestFinal = cands[0].route
        var bestLen = -1
        var bestCost = Double.POSITIVE_INFINITY
        for (c in 0 until min(2, cands.size)) {
            var ex = insertReachableLeftovers(cands[c].route, pts, maxJumpKm, lockStart, dist)
            ex = twoOpt(ex, dist, maxJumpKm, lockStart)
            ex = orOpt(ex, dist, lockStart, maxJumpKm)
            ex = twoOpt(ex, dist, maxJumpKm, lockStart)
            ex = insertReachableLeftovers(ex, pts, maxJumpKm, lockStart, dist)
            val cost = routeCost(ex, dist)
            if (ex.size > bestLen || (ex.size == bestLen && cost < bestCost)) {
                bestLen = ex.size
                bestCost = cost
                bestFinal = ex
            }
        }
        return bestFinal
    }

    fun buildClusters(source: List<Waypoint>, radiusKm: Double): List<List<Waypoint>> {
        if (source.isEmpty()) return emptyList()
        val dist = DistMatrix(source)
        val vis = BooleanArray(source.size)
        val clusters = ArrayList<List<Waypoint>>()
        for (i in source.indices) {
            if (vis[i]) continue
            vis[i] = true
            val q = ArrayList<Int>()
            val cl = ArrayList<Waypoint>()
            q.add(i)
            cl.add(source[i])
            var h = 0
            while (h < q.size) {
                val curIdx = q[h++]
                for (j in source.indices) {
                    if (!vis[j] && dist.kmIdx(curIdx, j) <= radiusKm) {
                        vis[j] = true
                        q.add(j)
                        cl.add(source[j])
                    }
                }
            }
            clusters.add(cl)
        }
        clusters.sortByDescending { it.size }
        return clusters
    }

    private fun getPrimaryClusterUnderThreshold(
        source: List<Waypoint>,
        maxJumpKm: Double,
        pin: LatLon?
    ): List<Waypoint> {
        val clusters = buildClusters(source, maxJumpKm)
        if (clusters.isEmpty()) return emptyList()
        var primary = clusters[0]
        if (pin != null) {
            val minSize = max(2, (primary.size * 0.25).toInt())
            val thresh = max(maxJumpKm * 1.5, 1.5)
            val pc = clusters.firstOrNull { c ->
                c.size >= minSize && c.any { p -> haversine(pin.lat, pin.lon, p.lat, p.lon) <= thresh }
            }
            if (pc != null) primary = pc
        }
        return primary
    }

    private fun expandToMinStops(
        currentRoute: List<Waypoint>,
        allBasePts: List<Waypoint>,
        targetMin: Int,
        pin: LatLon?
    ): List<Waypoint> {
        if (currentRoute.size >= targetMin || currentRoute.size >= allBasePts.size) return currentRoute
        val kept = currentRoute.mapTo(HashSet()) { it.id }
        val rem = allBasePts.filter { it.id !in kept }
        if (rem.isEmpty()) return currentRoute
        val remC = buildClusters(rem, 1.2)
        val sel = currentRoute.toMutableList()
        val used = HashSet<Int>()
        val cLat = if (sel.isNotEmpty()) sel.sumOf { it.lat } / sel.size else 0.0
        val c = cos(cLat * PI / 180.0)
        val cosL = if (c == 0.0) 1.0 else c

        while (sel.size < targetMin && used.size < remC.size) {
            var bestIdx = -1
            var bestSc = Double.POSITIVE_INFINITY
            for (ci in remC.indices) {
                if (ci in used) continue
                val cl = remC[ci]
                var minB = Double.POSITIVE_INFINITY
                for (a in cl) {
                    for (b in sel) {
                        val d = hypot((b.lon - a.lon) * 111.32 * cosL, (b.lat - a.lat) * 111.32)
                        if (d < minB) minB = d
                    }
                }
                val sc = estimateCooldownExact(minB) + minB * 0.35 - min(1.0, cl.size * 0.04)
                if (sc < bestSc) {
                    bestSc = sc
                    bestIdx = ci
                }
            }
            if (bestIdx == -1) break
            used.add(bestIdx)
            sel.addAll(remC[bestIdx])
        }
        return orderByCloseness(sel, pin)
    }

    private fun pruneTinySpikes(
        route: List<Waypoint>,
        maxJumpKm: Double,
        hasPin: Boolean,
        minKeep: Int
    ): List<Waypoint> {
        if (route.size <= 3 || route.size <= minKeep) return route
        val maxW = 0.9
        val pts = route.toMutableList()
        var changed = true
        while (changed && pts.size > 3 && pts.size > minKeep) {
            changed = false
            val n = pts.size
            val maxIsl = minOf(4, (n - 2) / 2, n - minKeep)
            if (maxIsl < 1) break
            if (!hasPin) {
                for (k in maxIsl downTo 1) {
                    if (pts.size - k < minKeep) continue
                    val gw = estimateCooldownExact(haversine(pts[k - 1].lat, pts[k - 1].lon, pts[k].lat, pts[k].lon))
                    var iw = 0.0
                    for (m in 0 until k - 1) {
                        iw += estimateCooldownExact(haversine(pts[m].lat, pts[m].lon, pts[m + 1].lat, pts[m + 1].lon))
                    }
                    if (gw >= 1.8 && ((gw + iw) / k) > maxW) {
                        pts.subList(0, k).clear()
                        changed = true
                        break
                    }
                }
                if (changed) continue
            }
            for (k in maxIsl downTo 1) {
                if (pts.size - k < minKeep) continue
                val si = n - k
                val gw = estimateCooldownExact(haversine(pts[si - 1].lat, pts[si - 1].lon, pts[si].lat, pts[si].lon))
                var iw = 0.0
                for (m in si until n - 1) {
                    iw += estimateCooldownExact(haversine(pts[m].lat, pts[m].lon, pts[m + 1].lat, pts[m + 1].lon))
                }
                if (gw >= 1.8 && ((gw + iw) / k) > maxW) {
                    pts.subList(si, n).clear()
                    changed = true
                    break
                }
            }
            if (changed) continue
            var win = 1
            while (win <= maxIsl && !changed) {
                if (pts.size - win < minKeep) {
                    win++
                    continue
                }
                for (i in 1..(pts.size - win - 1)) {
                    val j = i + win - 1
                    val dIn = haversine(pts[i - 1].lat, pts[i - 1].lon, pts[i].lat, pts[i].lon)
                    val dOut = haversine(pts[j].lat, pts[j].lon, pts[j + 1].lat, pts[j + 1].lon)
                    val dSkip = haversine(pts[i - 1].lat, pts[i - 1].lon, pts[j + 1].lat, pts[j + 1].lon)
                    if (dSkip > maxJumpKm) continue
                    var iw = 0.0
                    for (m in i until j) {
                        iw += estimateCooldownExact(haversine(pts[m].lat, pts[m].lon, pts[m + 1].lat, pts[m + 1].lon))
                    }
                    val ws = (estimateCooldownExact(dIn) + iw + estimateCooldownExact(dOut)) - estimateCooldownExact(dSkip)
                    if (ws >= 2.0 && (ws / win) > maxW) {
                        pts.subList(i, i + win).clear()
                        changed = true
                        break
                    }
                }
                win++
            }
        }
        val dist = DistMatrix(pts)
        var res = twoOpt(pts, dist, Double.POSITIVE_INFINITY, hasPin)
        res = orOpt(res, dist, hasPin, Double.POSITIVE_INFINITY)
        return twoOpt(res, dist, Double.POSITIVE_INFINITY, hasPin)
    }

    fun buildOptimizedList(
        source: List<Waypoint>,
        maxWaitMin: Double,
        minStopsTarget: Int,
        pruneSpikes: Boolean,
        startPin: LatLon?,
        dedupFirst: Boolean
    ): List<Waypoint> {
        val base = if (dedupFirst) deduplicate(source, 15.0) else source.toList()
        if (base.isEmpty()) return emptyList()
        val tMin = if (minStopsTarget > 0) min(minStopsTarget, base.size) else 0
        val maxKm = cooldownToMaxKm(maxWaitMin) + 1e-4
        val primary = getPrimaryClusterUnderThreshold(base, maxKm, startPin)
        var ordered = buildRouteUnderThreshold(primary, maxKm, startPin)
        if (tMin > 0 && ordered.size < tMin) {
            ordered = expandToMinStops(ordered, base, tMin, startPin)
        } else if (pruneSpikes) {
            ordered = pruneTinySpikes(ordered, maxKm, startPin != null, tMin)
        }
        return ordered
    }

    fun runAudit(
        waypoints: List<Waypoint>,
        maxWaitMin: Double,
        minStopsTarget: Int,
        pruneSpikes: Boolean,
        startPin: LatLon?,
        speedKmh: Double,
        skipHeavy: Boolean
    ): AuditResult {
        if (waypoints.size < 2) {
            return AuditResult(
                score = 100,
                tips = listOf(AuditTip("Load at least 2 stops to inspect cooldown jumps and route efficiency."))
            )
        }
        val curD = pathDistance(waypoints)
        val curS = pathTimeSummary(waypoints, speedKmh)
        val uniq = deduplicate(waypoints, 15.0)
        val dupCount = waypoints.size - uniq.size
        var over = 0
        var cds = 0
        var maxWaitSeen = 0.0
        var maxKmSeen = 0.0
        var jp = 0.0
        for (i in 1 until waypoints.size) {
            val d = haversine(waypoints[i - 1].lat, waypoints[i - 1].lon, waypoints[i].lat, waypoints[i].lon)
            val w = estimateCooldownExact(d)
            if (w > maxWaitMin + 0.02) {
                over++
                jp += min(25.0, 8.0 + (w - maxWaitMin) * 3.5)
            } else if (w > 0.5) {
                cds++
                jp += w * 0.7
            }
            if (w > maxWaitSeen) maxWaitSeen = w
            if (d > maxKmSeen) maxKmSeen = d
        }

        val runSim = !skipHeavy && waypoints.size <= 220
        var cutC = 0
        var cutW = 0.0
        var rDist = 0.0
        var rTime = 0.0
        if (runSim) {
            val sim = buildOptimizedList(waypoints, maxWaitMin, minStopsTarget, pruneSpikes, startPin, true)
            cutC = max(0, uniq.size - sim.size)
            cutW = max(0.0, curS.waitMin - pathTimeSummary(sim, speedKmh).waitMin)
            val reord = orderByCloseness(uniq, startPin)
            rDist = max(0.0, curD - pathDistance(reord))
            rTime = max(0.0, curS.totalCost - pathTimeSummary(reord, speedKmh).totalCost)
        }

        var score = 100 - min(25, dupCount * 2) - min(40, jp.roundToInt()) - min(20, cutC * 2 + (cutW * 1.5).roundToInt())
        if (curS.totalCost > 0.0) {
            score -= min(30, ((rTime / curS.totalCost) * 55.0).roundToInt())
        }
        score = score.coerceIn(5, 100)

        val tips = ArrayList<AuditTip>()
        if (!skipHeavy && waypoints.size > 220) {
            tips.add(AuditTip("Large route (${waypoints.size} stops) — tap Improve & Export to optimize."))
        }
        if (minStopsTarget > 0 && waypoints.size < minStopsTarget) {
            tips.add(AuditTip("Route has ${waypoints.size} stops (under $minStopsTarget-stop target).", AuditSeverity.WARN))
        }
        if (dupCount > 0) {
            tips.add(AuditTip("$dupCount duplicate stops (<15m apart).", AuditSeverity.WARN))
        }
        if (over > 0) {
            tips.add(
                AuditTip(
                    "$over hop(s) over ${formatWait(maxWaitMin)} CD (longest: ~${formatWait(maxWaitSeen)} / ${String.format(Locale.US, "%.2f", maxKmSeen)} km).",
                    AuditSeverity.ERROR
                )
            )
        } else if (cds > 0) {
            tips.add(AuditTip("All hops within ${formatWait(maxWaitMin)} CD (longest: ~${formatWait(maxWaitSeen)})."))
        }
        if (cutC > 0) {
            tips.add(AuditTip("Improving cuts $cutC stop(s), saving ~${formatWait(cutW)} cooldown."))
        }
        if (rDist > 0.25 || rTime > 0.5) {
            tips.add(
                AuditTip(
                    "Reordering by closeness saves ${String.format(Locale.US, "%.2f", rDist)} km (~${String.format(Locale.US, "%.1f", rTime)}m faster)."
                )
            )
        }
        if (tips.isEmpty()) {
            tips.add(AuditTip("Tightly organized by closeness within ${formatWait(maxWaitMin)} CD."))
        }
        return AuditResult(score = score, tips = tips)
    }

    fun buildGpxString(
        waypoints: List<Waypoint>,
        mode: ExportMode,
        renameStops: Boolean
    ): String {
        val sb = StringBuilder(waypoints.size * 96 + 256)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"GPXRouteOptimizerV14\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")

        fun inner(wp: Waypoint, i: Int): String {
            val stopName = if (!renameStops && wp.origName.isNotBlank()) wp.origName else "WP$i"
            val elePart = wp.ele?.takeIf { it.isNotBlank() }?.let { "<ele>${escapeXml(it)}</ele>" } ?: ""
            return "<name>${escapeXml(stopName)}</name>$elePart"
        }

        if (mode == ExportMode.BOTH) {
            waypoints.forEachIndexed { i, wp ->
                sb.append("  <wpt lat=\"${wp.lat}\" lon=\"${wp.lon}\">${inner(wp, i)}</wpt>\n")
            }
        }
        if (mode == ExportMode.TRK_ONLY) {
            sb.append("  <trk>\n    <name>Optimized_Route</name>\n    <trkseg>\n")
            waypoints.forEachIndexed { i, wp ->
                sb.append("      <trkpt lat=\"${wp.lat}\" lon=\"${wp.lon}\">${inner(wp, i)}</trkpt>\n")
            }
            sb.append("    </trkseg>\n  </trk>\n")
        } else {
            sb.append("  <rte>\n    <name>Optimized_Route</name>\n")
            waypoints.forEachIndexed { i, wp ->
                sb.append("    <rtept lat=\"${wp.lat}\" lon=\"${wp.lon}\">${inner(wp, i)}</rtept>\n")
            }
            sb.append("  </rte>\n")
        }
        sb.append("</gpx>")
        return sb.toString()
    }

    private fun escapeXml(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '&' -> append("&amp;")
                '\'' -> append("&apos;")
                '"' -> append("&quot;")
                else -> append(ch)
            }
        }
    }
}
