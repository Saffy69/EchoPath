# EchoPath

**Can you find a beacon with the map switched off?** EchoPath is a seated listening exercise for stereo headphones. Turn toward a virtual signal, listen for barriers and see how far you traveled to reach it.

![EchoPath browser preview with an overhead map, audio controls and a 15-degree right turn](docs/preview.png)

## Try it in a minute

Download this repository, open [docs/index.html](docs/index.html) in a modern browser and put on stereo headphones at low volume. The browser version runs locally without a server. It also works with GitHub Pages served from the docs folder.

1. Choose **Open water** and press **Start audio**. Turn right once. The ping should sound centered.
2. Press **Forward** 15 times. A rising sound marks arrival.
3. Select **Next room**. In **Breakwater**, walk straight toward the signal until you hear clicks. Turn and go around the barrier. The sound points straight to the beacon, even through obstacles.
4. Try **Switchback** with **Hide map**. Two barriers force you to change sides. Show the map again to check your trail.

Use the arrow keys to turn 15° or move half a meter. Press **M** for audio, **H** for the map, **P** for a ping or **R** to restart. Sound starts only on interaction and stops when the page is hidden.

| Cue | Meaning |
| --- | --- |
| Single ping | Beacon ahead. The louder ear gives the side. |
| Lower double ping | Beacon behind. Turn until it becomes a single ping. |
| Faster pings | The beacon is getting closer. |
| Dry clicks | Forward clearance below 1.5 m. Faster clicks mean less space. |
| Rising sweep | You reached the 0.6 m target zone. |

## Native PICO app

EchoPath uses Kotlin, PICO Spatial SDK 6.3.4 and a virtual 10 × 12 m room. A PICO window displays the map, clearance and movement controls. **3D tabletop** opens the immersive stage. Tap its gold beacon to replay the cue. For audio-only practice, close the stage, start sound and hide the map.

The Java simulation sweeps a disk of radius 0.25 m against walls and rounded obstacle boundaries. Android AudioTrack generates stereo PCM at 48 kHz. Equal-power panning follows the **virtual arrow's heading**. Turning your physical head does not steer it. The browser uses a separate Canvas and Web Audio implementation with the same room dimensions, thresholds and routes.

Stay seated. All movement is simulated. EchoPath cannot sense physical obstacles or guide real-world travel. No real-room scanning, microphone access or location data is involved.

### Build and launch

Use JDK 17, Android SDK Platform 35, build tools 36.1.0 and the included Gradle wrapper. Configure ANDROID_HOME or local.properties. The first build needs access to the configured Maven repositories. Follow [PICO's setup guide](https://developer.picoxr.com/document/spatial-sdk/set-up-development-environment/) for a compatible ARM64 PICO OS 6 target or official emulator.

```sh
./gradlew :app:assembleDebug
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n org.echopath.spatial/.LaunchActivity
```

The APK is a local debug build, excluded from source control. On Windows use gradlew.bat.

### Checks

```sh
./tests/run.sh
./tests/audio.sh
node tests/browser.cjs
```

The first script needs only a JDK. The second checks the native mixer's PCM output after a debug build. The browser test requires Playwright for Node and Chromium. Set CHROME to a system Chromium executable if needed.

**Prototype status** — The APK builds, and the automated checks cover all three routes, 3,000 clearance comparisons, stereo signal behavior, and offline browser interactions. Native rendering, tap targeting, panel fit, audio routing and comfort still need a PICO runtime test. The screenshot shows the browser prototype.

For a first device test, compare left and right turns with headphones, turn around to hear the double ping, and walk up to the middle barrier. Check that the panel and arrow agree after reopening the stage, that tapping the beacon replays the cue, and that leaving the app stops sound.
