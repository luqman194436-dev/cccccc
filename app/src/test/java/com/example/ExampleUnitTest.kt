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
    for (lvl in listOf(1, 3, 4)) {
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
            customAngleDeg = spec.customAngleDeg,
            isMystery = spec.isMystery,
          )
        }
      for (i in entities.indices) {
        val boxA = CollisionEngine.boxForVehicle(entities[i])
        for (j in i + 1 until entities.size) {
          val boxB = CollisionEngine.boxForVehicle(entities[j])
          assertFalse(
            "Level $lvl buses ${i + 1} (${entities[i].color}, x=${entities[i].x}, y=${entities[i].y}) and ${j + 1} (${entities[j].color}, x=${entities[j].x}, y=${entities[j].y}) overlap",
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
          remaining.joinToString { "#${it.id}(${it.color},ang=${it.effectiveAngleDeg},m=${it.isMystery},x=${it.x},y=${it.y})" },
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
  fun level4_mysteryBusesAreBlockedInitiallyAndRevealSequentially() {
    val def = LevelRepository.getLevel(4)
    assertEquals(52, def.vehicles.size)
    assertEquals(15, def.vehicles.count { it.isMystery })

    val entities =
      def.vehicles.mapIndexed { idx, spec ->
        VehicleEntity(
          id = idx + 1,
          color = spec.color,
          direction = spec.direction,
          capacity = spec.capacity,
          x = spec.x,
          y = spec.y,
          customAngleDeg = spec.customAngleDeg,
          isMystery = spec.isMystery,
        )
      }

    // Check every bus stays inside grid bounds
    for (v in entities) {
      val corners = CollisionEngine.boxForVehicle(v).corners()
      for ((px, py) in corners) {
        assertTrue("Bus #${v.id} x=$px out of bounds", px >= -0.05f && px <= def.gridCols + 0.05f)
        assertTrue("Bus #${v.id} y=$py out of bounds", py >= -0.05f && py <= def.gridRows + 0.05f)
      }
    }

    // Verify zero visual body overlap (tight margins) between all 52 buses
    for (i in entities.indices) {
      val a = entities[i]
      val visA =
        CollisionEngine.boxFor(
          cx = a.x,
          cy = a.y,
          lengthInCells = a.lengthInCells,
          widthInCells = a.widthInCells,
          angleDeg = a.effectiveAngleDeg,
          shrinkMargin = 0.03f,
          shrinkWidthMargin = 0.04f,
        )
      for (j in i + 1 until entities.size) {
        val b = entities[j]
        val visB =
          CollisionEngine.boxFor(
            cx = b.x,
            cy = b.y,
            lengthInCells = b.lengthInCells,
            widthInCells = b.widthInCells,
            angleDeg = b.effectiveAngleDeg,
            shrinkMargin = 0.03f,
            shrinkWidthMargin = 0.04f,
          )
        assertFalse(
          "Level 4 visual overlap between #${a.id}(x=${a.x},y=${a.y},ang=${a.effectiveAngleDeg}) and #${b.id}(x=${b.x},y=${b.y},ang=${b.effectiveAngleDeg})",
          CollisionEngine.overlaps(visA, visB),
        )
      }
    }

    // All 15 mystery buses must be blocked at start
    val initiallyClearMystery =
      entities.filter {
        it.isMystery && CollisionEngine.checkPath(it, entities, def.gridCols, def.gridRows).isClear
      }
    assertTrue(
      "Mystery buses should be blocked at start, but these were clear: " +
        initiallyClearMystery.joinToString { "#${it.id}(x=${it.x},y=${it.y},ang=${it.effectiveAngleDeg})" },
      initiallyClearMystery.isEmpty(),
    )

    // Simulate clearing clear buses one-by-one and verify every mystery bus opens before it can exit
    val sim = entities.toMutableList()
    var revealedCount = 0
    while (sim.isNotEmpty()) {
      // Reveal step matching revealClearMysteryVehicles
      for (k in sim.indices) {
        val v = sim[k]
        if (v.isMystery && CollisionEngine.checkPath(v, sim, def.gridCols, def.gridRows).isClear) {
          sim[k] = v.copy(isMystery = false)
          revealedCount++
        }
      }
      val nextClear =
        sim.firstOrNull { !it.isMystery && CollisionEngine.checkPath(it, sim, def.gridCols, def.gridRows).isClear }
      assertNotNull("Expected an unblocked revealed bus to exit (${sim.size} remaining)", nextClear)
      sim.remove(nextClear!!)
    }
    assertEquals(15, revealedCount)

    assertTrue("Level 4 must be DFS solvable", CollisionEngine.canClearAll(entities, emptyList(), def.gridCols, def.gridRows))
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
      val tallGeom = com.example.game.LaneGeometry(widthDp = 411f, heightDp = 915f, passengerSizeScale = 1.45f, trackShape = shape)
      for (frac in listOf(0f, 0.25f, 0.5f, 0.75f)) {
        val d = tallGeom.ringLenDp * frac
        val pts = (0..3).map { col -> tallGeom.passengerCoords(com.example.game.ConveyorSegment.RING, d, col, heightScale = 1.65f).second }
        val step01 = kotlin.math.hypot(pts[1].first - pts[0].first, pts[1].second - pts[0].second)
        val step12 = kotlin.math.hypot(pts[2].first - pts[1].first, pts[2].second - pts[1].second)
        val step23 = kotlin.math.hypot(pts[3].first - pts[2].first, pts[3].second - pts[2].second)
        assertTrue("$shape steps should stay equal ($step01, $step12, $step23)", kotlin.math.abs(step01 - step12) < 0.05f && kotlin.math.abs(step12 - step23) < 0.05f)
      }
    }
  }

  @Test
  fun level7_exactBusesHaveZeroOverlapsAllSizesAndAreSolvable() {
    val def = LevelRepository.getLevel(7)
    assertTrue(def.isOrthographicLot)
    assertEquals(13, def.gridCols)
    assertEquals(14, def.gridRows)
    assertEquals(66, def.vehicles.size)
    assertEquals(9, def.vehicles.count { it.capacity == 16 })
    assertEquals(23, def.vehicles.count { it.capacity == 24 })
    assertEquals(34, def.vehicles.count { it.capacity == 40 })
    assertEquals(2056, def.vehicles.sumOf { it.capacity })
    assertEquals(def.vehicles.sumOf { it.capacity }, def.passengerSequence.size)

    val entities =
      def.vehicles.mapIndexed { idx, spec ->
        VehicleEntity(
          id = idx + 1,
          color = spec.color,
          direction = spec.direction,
          capacity = spec.capacity,
          x = spec.x,
          y = spec.y,
          customAngleDeg = spec.customAngleDeg,
          isMystery = spec.isMystery,
          lengthOverrideCells = spec.lengthOverrideCells,
          widthOverrideCells = spec.widthOverrideCells,
        )
      }

    for (v in entities) {
      val corners = CollisionEngine.boxForVehicle(v).corners()
      for ((px, py) in corners) {
        assertTrue("Bus #${v.id} x=$px out of bounds", px >= 0f && px <= def.gridCols.toFloat())
        assertTrue("Bus #${v.id} y=$py out of bounds", py >= 0f && py <= def.gridRows.toFloat())
      }
    }

    for (i in entities.indices) {
      val a = entities[i]
      val colA = CollisionEngine.boxForVehicle(a)
      val visA =
        CollisionEngine.boxFor(
          cx = a.x,
          cy = a.y,
          lengthInCells = a.lengthInCells,
          widthInCells = a.widthInCells,
          angleDeg = a.effectiveAngleDeg,
          shrinkMargin = 0.03f,
          shrinkWidthMargin = 0.04f,
        )
      for (j in i + 1 until entities.size) {
        val b = entities[j]
        assertFalse(
          "Level 7 collision overlap between #${a.id} and #${b.id}",
          CollisionEngine.overlaps(colA, CollisionEngine.boxForVehicle(b)),
        )
        val visB =
          CollisionEngine.boxFor(
            cx = b.x,
            cy = b.y,
            lengthInCells = b.lengthInCells,
            widthInCells = b.widthInCells,
            angleDeg = b.effectiveAngleDeg,
            shrinkMargin = 0.03f,
            shrinkWidthMargin = 0.04f,
          )
        assertFalse(
          "Level 7 visual overlap between #${a.id} and #${b.id}",
          CollisionEngine.overlaps(visA, visB),
        )
      }
    }

    assertTrue("Level 7 must be greedy solvable", CollisionEngine.isGreedySolvable(entities, def.gridCols, def.gridRows))
    assertTrue("Level 7 must clear via DFS", CollisionEngine.canClearAll(entities, emptyList(), def.gridCols, def.gridRows))

    val ringRows = def.passengerSequence.take(184).chunked(4).map { it[0] }
    assertEquals(46, ringRows.size)
    // Boarding gate (6 o'clock): 6 rows BLUE
    assertEquals(List(6) { com.example.game.VehicleColor.BLUE }, ringRows.subList(0, 6))
    // Lower right (4-5 o'clock): 5 rows RED
    assertEquals(List(5) { com.example.game.VehicleColor.RED }, ringRows.subList(6, 11))
    // Upper right (1-3 o'clock): 7 rows WHITE
    assertEquals(List(7) { com.example.game.VehicleColor.WHITE }, ringRows.subList(11, 18))
    // Top crossing bridge: 6 rows RED
    assertEquals(List(6) { com.example.game.VehicleColor.RED }, ringRows.subList(18, 24))
    // Top crossing bridge left side: 5 rows BROWN
    assertEquals(List(5) { com.example.game.VehicleColor.BROWN }, ringRows.subList(24, 29))
    // Top-left curve: 2 rows BLUE
    assertEquals(List(2) { com.example.game.VehicleColor.BLUE }, ringRows.subList(29, 31))
    // Entire left curve down: 14 rows PURPLE
    assertEquals(List(14) { com.example.game.VehicleColor.PURPLE }, ringRows.subList(31, 45))
    // Bottom gate approach: 1 row BLUE
    assertEquals(com.example.game.VehicleColor.BLUE, ringRows[45])

    // Verify exact parity per color across all 66 buses
    val capacityByColor = def.vehicles.groupBy { it.color }.mapValues { (_, list) -> list.sumOf { it.capacity } }
    val passengersByColor = def.passengerSequence.groupingBy { it }.eachCount()
    assertEquals(capacityByColor, passengersByColor)
  }
}
