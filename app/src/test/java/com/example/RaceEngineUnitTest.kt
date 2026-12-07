package com.example

import com.example.data.RacePose
import com.example.data.TrackDefinition
import com.example.game.LocalRunnerPhysics
import com.example.game.RacePhysicsEngine
import com.example.game.TrackGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RaceEngineUnitTest {

    @Test
    fun trackGeneratorIsDeterministicAcrossDevices() {
        val trackA = TrackGenerator.generateObstacles(TrackDefinition.ROOFTOP, 98765L)
        val trackB = TrackGenerator.generateObstacles(TrackDefinition.ROOFTOP, 98765L)
        assertEquals(trackA, trackB)
        assertTrue(trackA.isNotEmpty())
    }

    @Test
    fun jumpAndDoubleJumpAdvanceAirborneState() {
        val start = LocalRunnerPhysics()
        val jumped = RacePhysicsEngine.triggerJump(start)
        assertEquals(RacePose.JUMP, jumped.pose)
        assertTrue(jumped.velY > 0f)

        val doubleJumped = RacePhysicsEngine.triggerJump(jumped)
        assertEquals(RacePose.DOUBLE_JUMP, doubleJumped.pose)
        assertEquals(2, doubleJumped.jumpsUsed)
    }

    @Test
    fun slideSetsSlidePoseOnGround() {
        val start = LocalRunnerPhysics(posY = 0f)
        val sliding = RacePhysicsEngine.triggerSlide(start)
        assertEquals(RacePose.SLIDE, sliding.pose)
        assertTrue(sliding.slideTimer > 0f)
    }

    @Test
    fun steppingRunnerReachesFinishLine() {
        val track = TrackDefinition.STADIUM
        val obstacles = TrackGenerator.generateObstacles(track, 42199L)
        var runner = LocalRunnerPhysics()
        var elapsed = 0L
        var steps = 0
        while (!runner.finished && steps < 1000) {
            elapsed += 30L
            runner = RacePhysicsEngine.step(runner, track, obstacles, 0.03f, elapsed)
            steps++
        }
        assertTrue(runner.finished)
        assertEquals(RacePose.FINISH, runner.pose)
        assertTrue(runner.finishTimeMs > 0L)
    }
}
