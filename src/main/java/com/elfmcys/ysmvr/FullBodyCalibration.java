package com.elfmcys.ysmvr;

import net.minecraft.world.phys.Vec3;
import net.minecraft.client.player.LocalPlayer;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import java.lang.ref.WeakReference;

/**
 * 全身 T 字校准：记录 T 字时模型 Root 与玩家实体、HMD 的偏移关系。
 * 站立时 Root 跟随实体；身体接近水平（躺/趴）时 Root 跟随 HMD 位移。
 */
public final class FullBodyCalibration {

    private static volatile boolean valid;
    private static Vec3 entityOffsetCal = Vec3.ZERO;
    private static Vec3 headOffsetCal = Vec3.ZERO;
    private static Vec3 rootModelCal = Vec3.ZERO;
    private static Vec3 waistOffsetCal = Vec3.ZERO;
    private static double waistHeightCal;
    private static float worldScaleCal = 1f;
    private static double headHeightCal;
    private static final Quaternionf REF_ROT_CAL = new Quaternionf();
    private record SensorAxes(WeakReference<LocalPlayer> player, String model, Vector3f left, Vector3f right,
                              Vector3f leftSole, Vector3f rightSole) {}
    private static volatile SensorAxes sensorAxes;

    static void setSensorAxes(LocalPlayer player, String model, Vector3f left, Vector3f right,
                              Vector3f leftSole, Vector3f rightSole) {
        sensorAxes = new SensorAxes(new WeakReference<>(player), model, left, right, leftSole, rightSole);
    }

    static Vector3f upperArmDirection(LocalPlayer player, String model, boolean left, Quaternionfc sensor) {
        var ref = sensorAxes;
        if (!valid || ref == null || ref.player.get() != player || !ref.model.equals(model)) return null;
        return UpperArmAxis.worldDirection(sensor, left ? ref.left : ref.right);
    }

    static Vector3f soleNormal(LocalPlayer player, String model, boolean left, Quaternionfc sensor) {
        var ref = sensorAxes;
        if (!valid || ref == null || ref.player.get() != player || !ref.model.equals(model)) return null;
        return UpperArmAxis.worldDirection(sensor, left ? ref.leftSole : ref.rightSole);
    }

    private FullBodyCalibration() {
    }

    // record() updates the root reference on each captured frame, before bindings are committed.
    // A cancelled guide must not leave a partial sample behind. Sensor axes are only set on success.
    static final class GuideSnapshot {
        private final boolean wasValid = valid;
        private final Vec3 entity = entityOffsetCal, head = headOffsetCal, root = rootModelCal, waist = waistOffsetCal;
        private final double waistY = waistHeightCal, headY = headHeightCal;
        private final float scale = worldScaleCal;
        private final Quaternionf ref = new Quaternionf(REF_ROT_CAL);

        void restore() {
            entityOffsetCal = entity;
            headOffsetCal = head;
            rootModelCal = root;
            waistOffsetCal = waist;
            waistHeightCal = waistY;
            headHeightCal = headY;
            worldScaleCal = scale;
            REF_ROT_CAL.set(ref);
            valid = wasValid;
        }
    }

    public static boolean valid() {
        return valid;
    }

    public static void record(Vec3 rootWorld, Vec3 entityPos, Vec3 headWorld, Vec3 waistWorld, Vec3 rootModelM,
                              Quaternionfc refRot) {
        record(rootWorld, entityPos, headWorld, waistWorld, rootModelM, refRot, 1f);
    }

    static void record(Vec3 rootWorld, Vec3 entityPos, Vec3 headWorld, Vec3 waistWorld, Vec3 rootModelM,
                       Quaternionfc refRot, float worldScale) {
        if (rootWorld == null || entityPos == null || headWorld == null || rootModelM == null) {
            return;
        }
        worldScaleCal = Float.isFinite(worldScale) && worldScale > 0 ? worldScale : 1f;
        entityOffsetCal = rootWorld.subtract(entityPos);
        headOffsetCal = rootWorld.subtract(headWorld);
        waistOffsetCal = waistWorld == null ? Vec3.ZERO : rootWorld.subtract(waistWorld);
        waistHeightCal = waistWorld == null ? 0.0 : rootWorld.distanceTo(waistWorld);
        headHeightCal = rootWorld.distanceTo(headWorld);
        rootModelCal = rootModelM;
        if (refRot != null) {
            REF_ROT_CAL.set(refRot);
        } else {
            REF_ROT_CAL.identity();
        }
        valid = true;
    }

    /** 目标 Root 世界位置：horizontal=true 时跟随 HMD，否则跟随实体。 */
    public static Vec3 rootWorldNow(Vec3 entityPosNow, Vec3 headWorldNow, boolean horizontal) {
        if (!valid) {
            return null;
        }
        if (horizontal && headWorldNow != null) {
            return headWorldNow.add(headOffsetCal);
        }
        return entityPosNow == null ? null : entityPosNow.add(entityOffsetCal);
    }

    public static Vec3 entityOffset() {
        return entityOffsetCal;
    }

    public static Vec3 waistOffset() {
        return waistOffsetCal;
    }

    static Vec3 waistOffset(float currentScale) {
        if (!Float.isFinite(currentScale) || currentScale <= 0 || currentScale == worldScaleCal) return waistOffsetCal;
        // Player-space waist height/reach scale about the entity; the model root retains its size.
        Vec3 waistFromEntity = entityOffsetCal.subtract(waistOffsetCal);
        return entityOffsetCal.subtract(waistFromEntity.scale(currentScale / worldScaleCal));
    }

    public static double headHeight() {
        return headHeightCal;
    }

    public static double waistHeight() {
        return waistHeightCal;
    }

    static double standingWaistAboveFeet(float currentScale) {
        if (!valid || waistHeightCal <= 0 || !Float.isFinite(currentScale) || currentScale <= 0) return Double.NaN;
        return (entityOffsetCal.y - waistOffsetCal.y) * currentScale / worldScaleCal;
    }

    public static Vec3 rootModelCal() {
        return rootModelCal;
    }

    public static void clear() {
        valid = false;
        sensorAxes = null;
    }
}
