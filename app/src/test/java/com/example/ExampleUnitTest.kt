package com.example

import com.example.game.CollisionEngine
import com.example.game.LevelRepository
import com.example.game.VehicleEntity
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun classicLevels_haveNoOverlapsAndAreSolvable() {
    for (lvl in listOf(1, 3)) {
      val def = LevelRepository.getLevel(lvl)
      val entities =
        def.vehicles.mapIndexed { idx, spec ->
          VehicleEntity(
            id = idx + 1,
            color = spec.color,
            direction = spec.direction,
            capacity = spec.capacity,
            x = spec.x,
            y = spec.y,
          )
        }
      for (i in entities.indices) {
        val boxA = CollisionEngine.boxForVehicle(entities[i])
        for (j in i + 1 until entities.size) {
          val boxB = CollisionEngine.boxForVehicle(entities[j])
          assertFalse(
            "Level $lvl buses ${i + 1} and ${j + 1} overlap",
            CollisionEngine.overlaps(boxA, boxB),
          )
        }
      }
      val remaining = entities.toMutableList()
      var progress = true
      while (remaining.isNotEmpty() && progress) {
        progress = false
        val iter = remaining.iterator()
        while (iter.hasNext()) {
          val v = iter.next()
          if (CollisionEngine.checkPath(v, remaining, def.gridCols, def.gridRows).isClear) {
            iter.remove()
            progress = true
          }
        }
      }
      assertTrue(
        "Level $lvl stuck (${remaining.size}): " +
          remaining.joinToString { "#${it.id}(${it.color},${it.direction},x=${it.x},y=${it.y})" },
        remaining.isEmpty(),
      )
      assertEquals(
        "Level $lvl passenger parity mismatch",
        def.vehicles.sumOf { it.capacity },
        def.passengerSequence.size,
      )
    }
  }

  @Test
  fun laneGeometry_packsFourColumnsCurbToCurb() {
    for (shape in com.example.game.TrackLoopShape.entries) {
      val geom = com.example.game.LaneGeometry(widthDp = 411f, heightDp = 915f, trackShape = shape)
      val ringRows = (geom.ringLenDp / geom.rowSpacingDp).toInt()
      assertTrue("$shape should pack 36..56 rows in ring (was $ringRows)", ringRows in 36..56)
      for (frac in listOf(0f, 0.25f, 0.5f, 0.75f)) {
        val d = geom.ringLenDp * frac
        val (_, c0) = geom.passengerCoords(com.example.game.ConveyorSegment.RING, d, 0)
        val (_, c3) = geom.passengerCoords(com.example.game.ConveyorSegment.RING, d, 3)
        val span = kotlin.math.hypot(c3.first - c0.first, c3.second - c0.second)
        val localHalf = geom.localSafeHalfRoadWidthDp(com.example.game.ConveyorSegment.RING, d)
        assertTrue(
          "$shape at frac=$frac span=$span should stay inside curbs (localHalf=$localHalf)",
          span >= localHalf * 0.80f && span <= localHalf * 2.00f,
        )
      }
    }
  }
}
