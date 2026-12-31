package org.echopath.spatial

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box as Panel
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.dsl.*
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.OpenStageResult
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.*

private val mint = Color(0xFF74F4D6)
private val gold = Color(0xFFFFC372)
private val dark = Color(0xFF071823)
private val ocean = Color(0xFF102D3E)
private val mist = Color(0xFFBAD0DC)
private val line = Color(0xFF30536A)
private val levels = listOf("Open water", "Breakwater", "Switchback")

class LaunchActivity : SpatialLaunchActivity() {
    override fun onPause() {
        (application as EchoApplication).session.mute()
        super.onPause()
    }
}

class EchoApplication : Application() {
    internal lateinit var session: Session
    override fun onCreate() {
        super.onCreate()
        session = Session(this)
        val model = session
        launch { echoPath(this, model) }
    }
}

// Changes to the simulation publish a snapshot shared by the panel and 3D stage.
internal class Session(app: Application) {
    private var room = Room(0)
    var pose by mutableStateOf(Pose(room))
        private set
    var level by mutableIntStateOf(0)
        private set
    var audible by mutableStateOf(false)
        private set
    var hidden by mutableStateOf(false)
    var stage by mutableStateOf(false)
    var notice by mutableStateOf("")
    private val audio = EchoAudio(app) {
        audible = false
        hidden = false
        notice = "Sound unavailable. Check audio output and try again."
    }
    fun select(index: Int) {
        level = index
        room = Room(level)
        publish()
    }
    fun turn(degrees: Int) { room.turn(degrees); publish() }
    fun step(length: Double) {
        val moved = room.move(length)
        publish()
        if (!moved) notice = if (length < 0) "Blocked behind. Turn or step forward." else "Blocked ahead. Turn or back up."
    }
    private fun publish() {
        notice = ""
        pose = Pose(room)
        audio.update(pose.bearing, pose.distance, pose.clearance, pose.arrived)
    }
    fun sound() {
        if (audible) mute() else {
            publish()
            audible = true
            audio.start()
        }
    }
    fun ping() { if (audible) audio.ping() else sound() }
    fun mute() {
        audible = false
        hidden = false
        audio.stop()
    }
}

internal class Pose(r: Room) {
    val x = r.x.toFloat()
    val z = r.z.toFloat()
    val heading = r.heading.toFloat()
    val goalX = r.goalX.toFloat()
    val goalZ = r.goalZ.toFloat()
    val obstacles = r.obstacles
    val steps = r.steps
    val arrived = r.arrived
    val distance = r.distance()
    val bearing = r.bearing()
    val clearance = r.clearance()
    val direction = when {
        arrived -> "Beacon reached"
        abs(bearing) < 3 -> "Straight ahead"
        else -> "${abs(bearing).roundToInt()}° " + if (bearing < 0) "left" else "right"
    }
}

private fun echoPath(scope: SpatialAppScope, s: Session) = with(scope) {
    DefaultWindowContainer {
        val nav = LocalSpatialNavigator.current
        val tasks = rememberCoroutineScope()
        var busy by remember { mutableStateOf(false) }
        DisposableEffect(s) { onDispose { s.mute() } }
        PicoTheme {
            Console(s, Modifier.windowConstraints(width = 920.dp, height = 620.dp), busy) {
                busy = true
                s.notice = ""
                tasks.launch {
                    try {
                        if (s.stage) nav.closeStage() else {
                            s.hidden = false
                            if (nav.openStage(id = "sonar", style = StageStyle.Full) !is OpenStageResult.Allowed)
                                s.notice = "Tabletop unavailable. Continue using the map."
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        s.notice = "Could not switch views. Check the PICO runtime."
                    } finally { busy = false }
                }
            }
        }
    }
    Stage(id = "sonar", immersion = Immersion(default = 100, min = 0, max = 100)) {
        DisposableEffect(s) {
            s.stage = true
            s.hidden = false
            onDispose { s.stage = false }
        }
        val p = s.pose
        EchoStage(p.x, p.z, p.heading, p.goalX, p.goalZ, p.obstacles, s::ping) {
            s.notice = "Could not load the tabletop. Continue with the map."
        }
    }
}

@Composable
private fun Control(name: String, active: Boolean = false, enabled: Boolean = true, hit: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Panel(Modifier.height(52.dp).background(if (active) mint else ocean, shape)
        .border(1.dp, line, shape).clickable(enabled = enabled, role = Role.Button, onClick = hit)
        .padding(horizontal = 17.dp), contentAlignment = Alignment.Center) {
        Text(name, color = if (!enabled) mist.copy(alpha = .5f) else if (active) dark else Color.White,
            fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Console(s: Session, modifier: Modifier, busy: Boolean, toggle: () -> Unit) {
    val p = s.pose
    val hide = s.hidden && !p.arrived
    val gap = Arrangement.spacedBy(10.dp)
    Column(modifier.background(dark).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
            Text("EchoPath", color = mint, fontSize = 31.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Control(if (s.audible) "Mute" else "Start audio", !s.audible, hit = s::sound)
            Control(if (s.stage) "Close tabletop" else "3D tabletop", enabled = !busy, hit = toggle)
            Control("Reset") { s.select(s.level) }
        }
        Row(horizontalArrangement = gap) {
            levels.forEachIndexed { i, name ->
                Control("0${i+1}   $name", s.level == i) { if (s.level != i) s.select(i) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Panel(Modifier.size(365.dp, 370.dp).background(ocean, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center) {
                if (hide) Text("Listening only", color = mint, fontSize = 23.sp) else MapView(p)
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (hide) "Follow the ping" else p.direction, color = gold, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(when {
                    p.arrived -> "${p.steps} steps  ·  ${p.steps * .5} m traveled"
                    hide -> "Map and distances hidden"
                    else -> "%.1f m to beacon   ·   %.1f m clear ahead".format(p.distance, p.clearance)
                }, color = Color.White, fontSize = 18.sp)
                if (p.arrived) {
                    Control(if (s.level == 2) "Start over" else "Next room", true) { s.select((s.level+1)%3) }
                } else {
                    Row(horizontalArrangement = gap) {
                        Control("Left 15°") { s.turn(-15) }
                        Control("Forward 0.5 m", true) { s.step(.5) }
                        Control("Right 15°") { s.turn(15) }
                    }
                    Row(horizontalArrangement = gap) {
                        Control("Back 0.5 m") { s.step(-.5) }
                        Control("Ping", hit = s::ping)
                        if (s.audible && !s.stage) Control(if (hide) "Show map" else "Hide map") { s.hidden = !hide }
                    }
                }
                Text("Listen with stereo headphones", color = mint, fontSize = 18.sp)
                Text("Turn toward the louder ear. Faster pings mean closer. A double ping means the beacon is behind you.", color = mist, fontSize = 16.sp)
                Text("Dry clicks warn of a barrier within 1.5 m ahead. Turn to find a way around it.", color = mist, fontSize = 16.sp)
            }
        }
        Text(s.notice.ifEmpty { "Stay seated. Move the virtual arrow only. EchoPath cannot detect real obstacles." },
            color = if (s.notice.isEmpty()) mist else gold, fontSize = 16.sp)
    }
}

@Composable
private fun MapView(p: Pose) {
    Canvas(Modifier.size(270.dp, 324.dp).semantics { contentDescription = "Room with ${p.obstacles.size} obstacles. ${p.direction}" }) {
        val m = size.width / 10
        fun pt(x: Float, z: Float) = Offset(x*m, (12-z)*m)
        for (i in 0..10) drawLine(line, pt(i.toFloat(),0f), pt(i.toFloat(),12f), 1.dp.toPx())
        for (i in 0..12) drawLine(line, pt(0f,i.toFloat()), pt(10f,i.toFloat()), 1.dp.toPx())
        p.obstacles.forEach {
            drawRect(Color(0xFF789ADB), pt((it.x-it.w/2).toFloat(),(it.z+it.d/2).toFloat()),
                Size(it.w.toFloat()*m,it.d.toFloat()*m))
        }
        val target = pt(p.goalX,p.goalZ)
        drawCircle(gold, m*.25f, target)
        for (i in 1..3) drawCircle(gold.copy(alpha = 1f/i), m*.5f*i, target, style = Stroke(2.dp.toPx()))
        val pos = pt(p.x, p.z)
        val a = Math.toRadians(p.heading.toDouble())
        fun tip(angle: Double, r: Float) = pos + Offset(sin(a+angle).toFloat(),-cos(a+angle).toFloat())*(r*m)
        drawCircle(dark, m*.68f, pos)
        drawPath(Path().apply {
            val t = tip(0.0,.62f)
            moveTo(t.x,t.y)
            for (v in listOf(tip(2.4,.56f),pos,tip(-2.4,.56f))) lineTo(v.x,v.y)
            close()
        }, mint)
    }
}
