package org.vivecraft.client_vr;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Compile-only signatures of the render poses in Vivecraft 1.20.1. */
public class VRData {
    public Vec3 origin;
    public float rotation_radians;
    public VRDevicePose hmd, center, eye0, eye1;

    public class VRDevicePose {
        public Vec3 getPosition() { throw new UnsupportedOperationException(); }
        public Vector3f getPositionF() { throw new UnsupportedOperationException(); }
    }
}
