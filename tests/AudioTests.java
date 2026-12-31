package org.echopath.spatial;

/** Inspect channel energy in 10 ms blocks from the actual APK mixer. Run with -ea. */
public class AudioTests {
    static long[][] blocks(double bearing, double distance, double clearance, boolean arrived) {
        var mixer = new Sonar();
        var pose = new Cue(bearing, distance, clearance, arrived);
        var energy = new long[150][2];
        var data = new short[960];
        for (int i = 0; i < energy.length; i++) {
            mixer.fill(data, pose, false);
            for (int j = 0; j < data.length; j++) energy[i][j % 2] += Math.abs((int)data[j]);
        }
        return energy;
    }

    public static void main(String[] args) {
        var left = blocks(-90, 8, 2, false);
        var right = blocks(90, 8, 2, false);
        var ahead = blocks(0, 8, 2, false);
        var behind = blocks(180, 8, 2, false);
        var goal = blocks(180, 0, 0, true);
        var near = blocks(0, 1, 2, false);
        var warning = blocks(0, 8, 0, false);
        assert left[0][0] > 0 && left[0][1] == 0;
        assert right[0][0] == 0 && right[0][1] > 0;
        assert ahead[0][1] == ahead[0][0] && ahead[0][0] > 0;
        assert behind[0][0] > 0 && behind[12][0] == 0 && behind[17][0] > 0 && ahead[20][0] == 0;
        assert goal[33][0] > 0 && goal[60][0] == 0 && goal[104][0] == 0;
        assert ahead[46][0] == 0 && near[46][0] > 0;
        assert warning[32][0] > 0 && ahead[32][0] == 0;
        System.out.println("Passed stereo pan, rear double ping, arrival, rate, obstacle warning.");
    }
}
