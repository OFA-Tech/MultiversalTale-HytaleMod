package net.ofatech.multiversaltale.domain.model.place;

/** A position, a direction or a speed, in blocks. */
public record Vec(double x, double y, double z) {

    public static final Vec ZERO = new Vec(0, 0, 0);

    public Vec plus(Vec other) {
        return new Vec(x + other.x, y + other.y, z + other.z);
    }

    public Vec minus(Vec other) {
        return new Vec(x - other.x, y - other.y, z - other.z);
    }

    public Vec times(double factor) {
        return new Vec(x * factor, y * factor, z * factor);
    }

    public double dot(Vec other) {
        return x * other.x + y * other.y + z * other.z;
    }

    public double length() {
        return Math.sqrt(dot(this));
    }

    /** The same direction with this length; a vector without a direction stays zero. */
    public Vec withLength(double wanted) {
        double length = length();
        return length == 0 ? ZERO : times(wanted / length);
    }
}
