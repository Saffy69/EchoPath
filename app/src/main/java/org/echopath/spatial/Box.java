package org.echopath.spatial;

/** Axis-aligned obstacle, described by center, full width and depth in metres. */
public final class Box {
    public final double x, z, w, d;

    public Box(double x, double z, double w, double d) {
        this.x = x;
        this.z = z;
        this.w = w;
        this.d = d;
    }

    /** Ray against the area forbidden to the center of a moving disk. */
    double contact(double px, double pz, double dx, double dz, double radius) {
        double left = x - w / 2, right = x + w / 2;
        double front = z - d / 2, back = z + d / 2;
        // Only the two near faces can be entered. Test the rounded corners
        // separately so diagonal motion can pass outside the disk radius.
        double hit = Double.POSITIVE_INFINITY;
        if (dx != 0) {
            double t = ((dx > 0 ? left - radius : right + radius) - px) / dx;
            double atZ = pz + dz * t;
            if (t >= 0 && atZ >= front && atZ <= back) hit = t;
        }
        if (dz != 0) {
            double t = ((dz > 0 ? front - radius : back + radius) - pz) / dz;
            double atX = px + dx * t;
            if (t >= 0 && atX >= left && atX <= right) hit = Math.min(hit, t);
        }
        for (int i = 0; i < 4; i++) {
            double vx = (i % 2 == 0 ? left : right) - px;
            double vz = (i < 2 ? front : back) - pz;
            double along = vx * dx + vz * dz;
            double across = vx * dz - vz * dx;
            double disc = radius * radius - across * across;
            if (along > 0 && disc >= -1e-12) {
                hit = Math.min(hit, along - Math.sqrt(Math.max(0, disc)));
            }
        }
        return hit;
    }
}
