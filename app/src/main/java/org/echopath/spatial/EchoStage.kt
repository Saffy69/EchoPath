package org.echopath.spatial

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture

@Composable
internal fun EchoStage(
    x: Float, z: Float, heading: Float, goalX: Float, goalZ: Float,
    obstacles: List<Box>, ping: () -> Unit, onError: () -> Unit
) = key(obstacles) {
    val context = LocalContext.current
    val replay by rememberUpdatedState(ping)
    val failed by rememberUpdatedState(onError)
    var board by remember { mutableStateOf<Board?>(null) }
    val beacon = board?.target
    DisposableEffect(Unit) {
        onDispose {
            board?.close()
            board = null
        }
    }
    SpatialView(
        modifier = Modifier.pointerInput(beacon) {
            if (beacon != null) {
                detectSpatialTapGesture(context, TargetEntity.hit(beacon)) { replay() }
            }
        },
        initial = { content, _ ->
            val newBoard = Board(content)
            try {
                newBoard.create(obstacles)
                newBoard.update(x, z, heading, goalX, goalZ)
                board = newBoard
            } catch (error: Exception) {
                Log.e("EchoPath", "Tabletop creation failed", error)
                newBoard.close()
                failed()
            }
        },
        update = { _, _ -> board?.update(x, z, heading, goalX, goalZ) }
    )
}

// Map coordinates are in virtual metres. +z is forward, the SDK's -Z.
private class Board(private val content: SpatialViewContent) : AutoCloseable {
    private val resources = mutableListOf<AutoCloseable>()
    private val palette = mutableMapOf<Int, UnlitMaterial>()
    private lateinit var cube: MeshResource
    private lateinit var drum: MeshResource
    private var root: Entity? = null
    private lateinit var listener: Entity
    private lateinit var beacon: Entity
    private lateinit var arrivalLight: Entity
    lateinit var target: Entity
        private set

    fun create(obstacles: List<Box>) {
        val deck = node("EchoPath tabletop")
        root = deck
        content.addEntity(deck)
        transform(deck).apply {
            // 1.1 m wide, raked towards a seated viewer.
            setPosition(Vector3(-.55f, -.56f, -.93f))
            setEulerAngles(EulerAngles(17f, 0f, 0f))
            setScaleVector(Vector3(.11f, .11f, .11f))
        }
        cube = keep(MeshResource.createBox(Vector3(1f, 1f, 1f)))
        drum = keep(MeshResource.createCylinder(.5f, 1f))
        block(deck, "Housing", 5.0, -.16, 6.0, 10.2, .23, 12.2, 0x0B1629)
        block(deck, "Edge light", 5.0, -.05, 6.0, 10.09, .06, 12.09, 0x42B7CF)
        block(deck, "Ocean", 5.0, -.015, 6.0, 10.0, .03, 12.0, 0x102743)
        for (x in 1..9) block(deck, "Grid X", x.toDouble(), .002, 6.0, .018, .004, 12.0, 0x214564)
        for (z in 1..11) block(deck, "Grid Z", 5.0, .004, z.toDouble(), 10.0, .004, .018, 0x214564)
        for (x in listOf(.0, 10.0)) {
            for (z in listOf(.0, 12.0)) {
                block(deck, "Corner", x, .026, z, .15, .055, .15, 0xCCF3FF)
            }
        }
        obstacles.forEach { b ->
            block(deck, "Footing", b.x, .06, b.z, b.w, .12, b.d, 0x091526)
            block(deck, "Barrier", b.x, .35, b.z, b.w, .48, b.d, 0x26559F)
            block(deck, "Blue trim", b.x, .6, b.z, b.w, .04, b.d, 0xABCFFF)
            block(deck, "Cap", b.x, .635, b.z, b.w * .96, .04, b.d * .96, 0x558FEB)
        }

        listener = node("Listener", deck)
        disc(listener, "Locator", .10, Room.RADIUS * 2, .08, 0x0B172A)
        disc(listener, "Position", .15, .44, .035, 0x18BCA7)
        disc(listener, "Centre", .18, .21, .04, 0xD8FFF6)
        disc(listener, "Heading mast", .46, .07, .55, 0x62FFE0)
        block(listener, "Arrow shaft", .0, .74, .21, .1, .12, .48, 0x62FFE0)
        for (sign in listOf(-1, 1)) {
            val arm = block(listener, "Heading", sign * .15, .74, .29, .108, .125, .55, 0x62FFE0)
            transform(arm).setEulerAngles(EulerAngles(0f, 40f * sign, 0f))
        }

        beacon = node("Beacon", deck)
        // Concentric terraces read as ripples from above, without transparent draw ordering.
        disc(beacon, "Arrival radius", .02, Room.GOAL_RADIUS * 2, .02, 0xFFD05B)
        disc(beacon, "Outer well", .036, 1.12, .018, 0x3D3540)
        disc(beacon, "Inner ripple", .05, .91, .018, 0xFFD05B)
        disc(beacon, "Inner well", .065, .83, .018, 0x63472B)
        disc(beacon, "Plinth", .15, .65, .17, 0xF29331)
        disc(beacon, "Lantern", .61, .35, .79, 0xFFD054)
        disc(beacon, "Crown", 1.04, .56, .12, 0xFFF5C3)
        disc(beacon, "Light", 1.16, .34, .16, 0xFFBC3F)
        arrivalLight = disc(beacon, "Arrived", 1.29, .61, .11, 0x62FFE0)
        // Give the slender lamp a forgiving hit volume without clipping its visible crown.
        target = node("Tap to hear the beacon", beacon)
        transform(target).setPosition(Vector3(0f, .64f, 0f))
        val hit = keep(ShapeResource.createBox(Vector3(.85f, 1.28f, .85f)))
        target.components.set(InteractableComponent())
        target.components.set(CollisionComponent(
            collisionShape = listOf(hit), physicsMaterial = keep(PhysicsMaterialResource())
        ))
    }

    fun update(x: Float, z: Float, heading: Float, goalX: Float, goalZ: Float) {
        transform(listener).apply {
            setPosition(Vector3(x, 0f, -z))
            setEulerAngles(EulerAngles(0f, -heading, 0f))
        }
        transform(beacon).setPosition(Vector3(goalX, 0f, -goalZ))
        val arrived = kotlin.math.hypot(goalX - x, goalZ - z) <= Room.GOAL_RADIUS + 1e-6
        arrivalLight.enabled = arrived
        listener.enabled = !arrived
    }

    private fun node(label: String, parent: Entity? = null) = Entity().apply {
        setName(label)
        if (components[TransformComponent::class.java] == null) components.set(TransformComponent())
        parent?.addChild(this)
    }

    private fun transform(entity: Entity) = checkNotNull(entity.components[TransformComponent::class.java])

    private fun block(parent: Entity, name: String, x: Double, y: Double, z: Double,
                      w: Double, h: Double, d: Double, rgb: Int, mesh: MeshResource = cube) =
        node(name, parent).apply {
            val material = palette.getOrPut(rgb) {
                keep(UnlitMaterial.create(BlendingMode.OPAQUE)).apply {
                    setBaseColor(Color4((rgb shr 16) / 255f, ((rgb shr 8) and 255) / 255f, (rgb and 255) / 255f, 1f))
                }
            }
            components.set(ModelComponent(mesh, material))
            transform(this).apply {
                setPosition(Vector3(x.toFloat(), y.toFloat(), -z.toFloat()))
                setScaleVector(Vector3(w.toFloat(), h.toFloat(), d.toFloat()))
            }
        }

    private fun disc(parent: Entity, name: String, height: Double, diameter: Double, thickness: Double, rgb: Int) =
        block(parent, name, .0, height, .0, diameter, thickness, diameter, rgb, drum)

    private fun <T : AutoCloseable> keep(resource: T) = resource.also { resources.add(it) }

    override fun close() {
        root?.let { deck ->
            runCatching { if (deck.valid) content.removeEntity(deck) }.onFailure { Log.w("EchoPath", "Detach", it) }
            runCatching { if (deck.valid) deck.destroy() }.onFailure { Log.w("EchoPath", "Destroy", it) }
        }
        root = null
        resources.asReversed().forEach { runCatching { it.close() }.onFailure { Log.w("EchoPath", "Release", it) } }
        resources.clear()
        palette.clear()
    }
}
