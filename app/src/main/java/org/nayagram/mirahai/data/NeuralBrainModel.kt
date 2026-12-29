package org.nayagram.mirahai.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Semantic bucket for color-coding real user memories inside the 3D Neural Brain. */
enum class MemoryCategory(val label: String, val colorHex: Long) {
    PROJECTS("Projects", 0xFF22D3EE),
    PREFERENCES("Preferences", 0xFFFBBF24),
    PEOPLE("People", 0xFFEC4899),
    PINNED("Pinned", 0xFFA855F7),
    NOTES("Notes", 0xFF10B981)
}

/** Deterministic 3D point representing part of the dual-hemisphere holographic brain lattice. */
data class BrainPoint(
    val x: Float,
    val y: Float,
    val z: Float,
    val hemisphere: Int // -1 left, +1 right
)

/** Edge connecting two nearby brain lattice points for glowing neural pathways. */
data class BrainEdge(
    val fromIndex: Int,
    val toIndex: Int,
    val phase: Float
)

/** Real saved memory mapped onto a 3D coordinate inside the brain mesh. */
data class NeuralMemoryNode(
    val noteId: String,
    val text: String,
    val createdAt: Long,
    val category: MemoryCategory,
    val x: Float,
    val y: Float,
    val z: Float
)

/** Projected 2D screen coordinate with normalized depth for back-to-front rendering. */
data class ProjectedPoint(
    val screenX: Float,
    val screenY: Float,
    val depth: Float, // -1 back .. +1 front
    val perspective: Float
)

/** Lightweight pure-math 3D holographic brain generator and projector (no 3D engine needed). */
object NeuralBrainModel {

    private val PROJECT_KEYWORDS = listOf(
        "project", "app", "build", "mirah", "jarvis", "code", "github", "work", "play store",
        "প্রজেক্ট", "অ্যাপ", "কাজ", "কোড", "বিল্ড"
    )
    private val PREFERENCE_KEYWORDS = listOf(
        "prefer", "like", "love", "favorite", "favourite", "theme", "voice", "language", "night", "morning",
        "পছন্দ", "ভালো লাগে", "থীম", "ভয়েস", "ভাষা", "রাত", "সকাল"
    )
    private val PEOPLE_KEYWORDS = listOf(
        "friend", "brother", "sister", "mom", "dad", "mother", "father", "wife", "husband", "team", "name",
        "বন্ধু", "ভাই", "বোন", "মা", "বাবা", "নাম", "পরিবার", "টিম"
    )
    private val PINNED_KEYWORDS = listOf(
        "remember", "important", "always", "goal", "remind", "must", "pinned", "urgent",
        "মনে রাখো", "জরুরি", "গুরুত্বপূর্ণ", "লক্ষ্য", "রিমাইন্ড"
    )

    fun classify(text: String): MemoryCategory {
        val lower = text.lowercase()
        return when {
            PINNED_KEYWORDS.any { it in lower } -> MemoryCategory.PINNED
            PEOPLE_KEYWORDS.any { it in lower } -> MemoryCategory.PEOPLE
            PREFERENCE_KEYWORDS.any { it in lower } -> MemoryCategory.PREFERENCES
            PROJECT_KEYWORDS.any { it in lower } -> MemoryCategory.PROJECTS
            else -> MemoryCategory.NOTES
        }
    }

    /** Generates a lightweight dual-hemisphere 3D point cloud resembling a human brain. */
    fun generateMesh(pointCount: Int = 180): Pair<List<BrainPoint>, List<BrainEdge>> {
        val count = pointCount.coerceIn(60, 260)
        val perHemi = count / 2
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        val points = ArrayList<BrainPoint>(count)

        for (hemiIdx in 0..1) {
            val hemi = if (hemiIdx == 0) -1 else 1
            for (i in 0 until perHemi) {
                val t = if (perHemi <= 1) 0f else i.toFloat() / (perHemi - 1).toFloat()
                // Spherical shell distribution sculpted into an elongated cerebral hemisphere
                val yNorm = 1f - 2f * t
                val ringR = sqrt((1f - yNorm * yNorm).coerceAtLeast(0f))
                val theta = goldenAngle * i + hemiIdx * 1.17f

                var ux = cos(theta) * ringR
                var uz = sin(theta) * ringR
                var uy = yNorm

                // Subtle cortical gyrus ripple (periodic & smooth)
                val ripple = 1f + 0.065f * sin(ux * 6.5f + uz * 4.2f) * cos(uy * 5.0f)

                // Flatten medial fissure face so the two hemispheres clearly separate
                val medialPush = if ((hemi < 0 && ux > 0f) || (hemi > 0 && ux < 0f)) 0.28f else 0.78f
                val bx = hemi * 0.34f + ux * 0.44f * medialPush * ripple
                // Longer front-to-back (Z), gentle arch vertically (Y)
                val by = (uy * 0.56f - (uz * uz) * 0.09f) * ripple + 0.04f
                val bz = uz * 0.92f * ripple

                // Slight cerebellum bulge under posterior base
                val cerebellumAdjust = if (uy < -0.35f && uz < -0.2f) 0.14f else 0f
                points.add(BrainPoint(x = bx, y = by - cerebellumAdjust * 0.35f, z = bz, hemisphere = hemi))
            }
        }

        // Connect nearest neighbors within each hemisphere + selective corpus callosum bridges
        val edges = ArrayList<BrainEdge>()
        val maxDistSq = 0.20f
        for (i in points.indices) {
            val a = points[i]
            var links = 0
            for (j in i + 1 until points.size) {
                if (links >= 2) break
                val b = points[j]
                val dx = a.x - b.x
                val dy = a.y - b.y
                val dz = a.z - b.z
                val dSq = dx * dx + dy * dy + dz * dz
                val sameHemi = a.hemisphere == b.hemisphere
                val isBridge = !sameHemi && abs(a.x) < 0.44f && abs(b.x) < 0.44f && dSq < 0.22f
                if ((sameHemi && dSq < maxDistSq) || isBridge) {
                    edges.add(BrainEdge(i, j, phase = ((i * 31 + j * 17) % 628) / 100f))
                    links++
                }
            }
        }

        return points to edges
    }

    /** Deterministically places real saved user memory notes inside the 3D brain volume. */
    fun mapMemoryNotes(notes: List<MirahMemoryStore.MemoryNote>): List<NeuralMemoryNode> {
        if (notes.isEmpty()) return emptyList()
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        return notes.mapIndexed { idx, note ->
            val category = classify(note.text)
            val hash = abs(note.id.hashCode())
            val hemi = if (idx % 2 == 0) 1f else -1f
            val frac = if (notes.size == 1) 0.5f else idx.toFloat() / (notes.size - 1).toFloat()
            val y = (0.42f - 0.84f * frac).coerceIn(-0.48f, 0.48f)
            val angle = idx * goldenAngle + (hash % 37) * 0.1f
            val radial = 0.20f + ((hash % 100) / 100f) * 0.26f
            val x = hemi * (0.18f + abs(cos(angle)) * radial * 0.85f)
            val z = sin(angle) * 0.68f
            NeuralMemoryNode(
                noteId = note.id,
                text = note.text,
                createdAt = note.createdAt,
                category = category,
                x = x,
                y = y,
                z = z
            )
        }
    }

    fun project(
        x: Float,
        y: Float,
        z: Float,
        yawRad: Float,
        pitchRad: Float,
        radiusPx: Float,
        centerX: Float,
        centerY: Float
    ): ProjectedPoint {
        val cosY = cos(yawRad)
        val sinY = sin(yawRad)
        val x1 = x * cosY - z * sinY
        val z1 = x * sinY + z * cosY

        val cosP = cos(pitchRad)
        val sinP = sin(pitchRad)
        val y2 = y * cosP - z1 * sinP
        val z2 = y * sinP + z1 * cosP

        val perspective = 1f / (1f - (z2 * 0.30f).coerceIn(-0.6f, 0.6f))
        return ProjectedPoint(
            screenX = centerX + x1 * radiusPx * perspective,
            screenY = centerY - y2 * radiusPx * perspective,
            depth = z2.coerceIn(-1f, 1f),
            perspective = perspective
        )
    }
}
