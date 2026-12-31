package org.echopath.spatial;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Virtual room, in metres. +x is right, +z is forward, heading increases clockwise.
 * Read pose from the fields, change it via turn() and move() on the UI thread.
 */
public final class Room {
    public static final double WIDTH = 10, DEPTH = 12, RADIUS = 0.25, GOAL_RADIUS = 0.60;
    public final double goalX, goalZ;
    public final List<Box> obstacles;
    public double x = 5, z = 1, heading;
    public int steps;
    public boolean arrived;

    public Room(int level) {
        switch (level) {
            case 0:
                goalX = 7;
                goalZ = 8.5;
                obstacles = Collections.emptyList();
                break;
            case 1:
                goalX = 5;
                goalZ = 11;
                obstacles = Collections.singletonList(new Box(5, 6, 3, 2));
                break;
            case 2:
                goalX = 5;
                goalZ = 11;
                obstacles = Collections.unmodifiableList(Arrays.asList(
                    new Box(3.5, 4, 6, 1), new Box(6.5, 8, 6, 1)));
                break;
            default:
                throw new IllegalArgumentException("Unknown level " + level);
        }
    }

    public void turn(int degrees) {
        if (!arrived) heading = (heading + degrees % 360 + 360) % 360;
    }

    /** Accept or reject the entire step, including the reverse path for a negative step. */
    public boolean move(double meters) {
        if (arrived || !Double.isFinite(meters) || meters == 0) return false;
        double radians = Math.toRadians(heading);
        double dx = Math.sin(radians), dz = Math.cos(radians);
        double available = meters > 0 ? clearance(dx, dz) : clearance(-dx, -dz);
        if (Math.abs(meters) >= available - 1e-10) return false;
        x += meters * dx;
        z += meters * dz;
        steps++;
        arrived = distance() <= GOAL_RADIUS + 1e-10;
        return true;
    }

    /** Signed bearing, degrees in [-180, 180). Negative is left. */
    public double bearing() {
        double target = Math.toDegrees(Math.atan2(goalX - x, goalZ - z));
        return (target - heading + 540) % 360 - 180;
    }

    public double distance() {
        return Math.hypot(goalX - x, goalZ - z);
    }

    /** Forward travel until contact with a wall or an obstacle, in metres. */
    public double clearance() {
        double radians = Math.toRadians(heading);
        return clearance(Math.sin(radians), Math.cos(radians));
    }

    private double clearance(double dx, double dz) {
        double nearest = Math.min(wall(x, dx, WIDTH), wall(z, dz, DEPTH));
        for (Box box : obstacles) {
            nearest = Math.min(nearest, box.contact(x, z, dx, dz, RADIUS));
        }
        return nearest;
    }

    private static double wall(double position, double velocity, double size) {
        if (velocity == 0) return Double.POSITIVE_INFINITY;
        return ((velocity > 0 ? size - RADIUS : RADIUS) - position) / velocity;
    }
}
