package org.echopath.spatial;

import java.util.Random;

public final class RoomTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void close(double actual, double expected) {
        check(Math.abs(actual - expected) < 1e-8, "Expected " + expected + ", got " + actual);
    }

    private static void walk(int level, int... turnsAndSteps) {
        Room room = new Room(level);
        int steps = 0;
        for (int j = 0; j < turnsAndSteps.length; j += 2) {
            room.turn(turnsAndSteps[j]);
            for (int i = 0; i < turnsAndSteps[j+1]; i++) {
                check(room.move(0.5), "Route blocked in room " + level);
                steps++;
            }
        }
        check(room.arrived && room.steps == steps, "Missed beacon in room " + level);
        double angle = room.heading;
        room.turn(15);
        close(room.heading, angle);
        check(!room.move(-0.5) && room.steps == steps, "Moving after arrival");
    }

    private static void bearingsAndWalls() {
        Room room = new Room(1);
        close(room.distance(), 10);
        close(room.bearing(), 0);
        close(room.clearance(), 3.75);
        room.turn(-90);
        close(room.heading, 270);
        close(room.bearing(), 90);
        close(room.clearance(), 4.75);
        room.turn(180);
        close(room.bearing(), -90);
        room.turn(90);
        close(room.bearing(), -180);
        close(room.clearance(), 0.75);
        check(!room.move(0.75), "Contact with wall");
        check(!room.move(-8), "Reversed through obstacle");
        check(!room.move(Double.NaN), "Accepted invalid input");
        check(room.steps == 0, "Blocked attempts counted");
        close(room.z, 1);
        check(room.move(-0.5), "Reverse step rejected");
        close(room.z, 1.5);
        room.turn(900);
        close(room.heading, 0);
        close(room.clearance(), 3.25);
        check(!room.move(7), "Tunneled through obstacle");
        close(room.z, 1.5);
    }

    private static void corners() {
        Box obstacle = new Box(5, 6, 3, 2);
        // A square expansion would incorrectly stop these rays at 3.75 m.
        close(obstacle.contact(3.3, 1, 0, 1, 0.25), 3.85);
        close(obstacle.contact(3.25, 1, 0, 1, 0.25), 4);
        check(obstacle.contact(3.249, 1, 0, 1, 0.25) == Double.POSITIVE_INFINITY, "False corner hit");
    }

    // Independent point-to-box distance check along paths through all room layouts.
    private static double gap(Room r, double travel) {
        double x = r.x + travel * Math.sin(Math.toRadians(r.heading));
        double z = r.z + travel * Math.cos(Math.toRadians(r.heading));
        double nearest = Math.min(Math.min(x, 10 - x), Math.min(z, 12 - z));
        for (Box b : r.obstacles) {
            double dx = Math.max(0, Math.abs(x - b.x) - b.w / 2);
            double dz = Math.max(0, Math.abs(z - b.z) - b.d / 2);
            nearest = Math.min(nearest, Math.hypot(dx, dz));
        }
        return nearest - 0.25;
    }

    private static void probe() {
        Random random = new Random(743);
        for (int level = 0; level < 3; level++) {
            Room room = new Room(level);
            for (int i = 0; i < 1000; i++) {
                if (room.arrived) room = new Room(level);
                room.turn(random.nextInt(360));
                double ahead = room.clearance();
                check(ahead > 0 && ahead < 16, "Invalid forward distance");
                close(gap(room, ahead), 0);
                for (double d = 0; d < ahead; d += 0.05) {
                    check(gap(room, d) > -1e-9, "Crossed an earlier contact");
                }
                room.move(random.nextBoolean() ? 0.5 : -0.5);
                check(gap(room, 0) > 0, "Pose in collision");
            }
        }
    }

    public static void main(String[] args) {
        bearingsAndWalls();
        corners();
        walk(0, 15, 15);
        walk(1, 90, 4, -90, 16, -45, 5);
        walk(2, 90, 5, -90, 10, -90, 10, 90, 8, 75, 5);
        probe();
        System.out.println("Passed all 3 routes, bearings, walls, reverse, corner contact and 3000 ray checks.");
    }
}
