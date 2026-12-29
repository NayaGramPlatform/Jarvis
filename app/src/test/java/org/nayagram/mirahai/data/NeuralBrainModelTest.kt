package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuralBrainModelTest {

    @Test
    fun generatesBalancedDualHemisphereMesh() {
        val (points, edges) = NeuralBrainModel.generateMesh(160)
        assertEquals(160, points.size)
        assertTrue(points.count { it.hemisphere < 0 } == 80)
        assertTrue(points.count { it.hemisphere > 0 } == 80)
        assertTrue("Expected glowing neural edges", edges.size > 80)
        assertTrue(edges.all { it.fromIndex in points.indices && it.toIndex in points.indices })
    }

    @Test
    fun classifiesEnglishAndBanglaMemories() {
        assertEquals(MemoryCategory.PROJECTS, NeuralBrainModel.classify("Building Mirah AI app on GitHub"))
        assertEquals(MemoryCategory.PREFERENCES, NeuralBrainModel.classify("I prefer dark theme at night"))
        assertEquals(MemoryCategory.PEOPLE, NeuralBrainModel.classify("My brother name is Hasan"))
        assertEquals(MemoryCategory.PINNED, NeuralBrainModel.classify("মনে রাখো আমার জরুরি মিটিং আছে"))
        assertEquals(MemoryCategory.NOTES, NeuralBrainModel.classify("Bought groceries today"))
    }

    @Test
    fun mapsRealMemoryNotesDeterministicallyInsideBounds() {
        val notes = listOf(
            MirahMemoryStore.MemoryNote("id-1", "Building Mirah AI project", 100L),
            MirahMemoryStore.MemoryNote("id-2", "Prefer blue neon theme", 200L)
        )
        val mapped = NeuralBrainModel.mapMemoryNotes(notes)
        assertEquals(2, mapped.size)
        assertEquals(MemoryCategory.PROJECTS, mapped[0].category)
        assertEquals(MemoryCategory.PREFERENCES, mapped[1].category)
        assertTrue(mapped.all { it.x in -1f..1f && it.y in -1f..1f && it.z in -1f..1f })
    }

    @Test
    fun projectionProducesFiniteDepthSortedCoords() {
        val p = NeuralBrainModel.project(0.4f, 0.2f, 0.8f, 0.5f, 0.2f, 200f, 300f, 400f)
        assertTrue(p.screenX.isFinite() && p.screenY.isFinite())
        assertTrue(p.depth in -1f..1f)
        assertTrue(p.perspective > 0f)
    }
}
