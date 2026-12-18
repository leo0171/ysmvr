package com.elfmcys.ysmvr;

import com.elfmcys.yesstevemodel.capability.PlayerCapability;
import com.elfmcys.yesstevemodel.client.renderer.ModelPreviewRenderer;
import com.elfmcys.yesstevemodel.config.GeneralConfig;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.data.VRBodyPart;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class DetachedHands {
    private record Pair(List<DetachedHandMesh.Face> left, List<DetachedHandMesh.Face> right) {}
    private static final Map<GeoModel, Pair> meshes = new WeakHashMap<>();
    private static long verifyUntil;
    private static int verifyEyes;
    private static LocalPlayer submittedPlayer;
    private static String submittedEye;

    static void requestVerification() {
        verifyUntil = System.nanoTime() + 750_000_000L;
        verifyEyes = 3;
    }

    static void tickVerification() {
        if (verifyEyes != 0 && System.nanoTime() > verifyUntil) {
            YsmVrMod.LOGGER.info("[ysmvr][verify] detachedHands no world sample for left={} right={}",
                    (verifyEyes & 1) != 0, (verifyEyes & 2) != 0);
            verifyEyes = 0;
        }
    }

    public static void beginWorldPass() {
        submittedPlayer = null;
        submittedEye = null;
    }

    private static Pair pair(LocalPlayer player) {
        var cap = PlayerCapability.get(player).orElse(null);
        if (cap == null || !cap.isModelActive() || cap.getCurrentModel() == null || cap.getTextureLocation() == null) return null;
        var model = cap.getCurrentModel();
        var mesh = model.getGeoModel();
        if (mesh == null || mesh.bakedBones == null || mesh.bakedBones.isEmpty()) return null;
        return meshes.computeIfAbsent(mesh, k -> new Pair(
                DetachedHandMesh.bake(k.bakedBones, ModernYsmBridge.INSTANCE.getItemAnchorBone(player, "LeftHand")),
                DetachedHandMesh.bake(k.bakedBones, ModernYsmBridge.INSTANCE.getItemAnchorBone(player, "RightHand"))));
    }

    public static boolean supported(LocalPlayer player) {
        if (player == null || !ModList.get().isLoaded("yes_steve_model") || ActiveBridge.get() != ModernYsmBridge.INSTANCE) return false;
        var shapes = pair(player);
        return shapes != null && !shapes.left.isEmpty() && !shapes.right.isEmpty();
    }

    static boolean supportsMode(int mode) {
        return (mode >= 0 && mode <= 3) || mode == 5;
    }

    private static boolean requested(LocalPlayer player) {
        if (!ClientSetup.isTrackingEnabled()
                || Minecraft.getInstance().getCameraEntity() != player
                || !ModList.get().isLoaded("yes_steve_model")) return false;
        var bridge = ActiveBridge.get();
        return bridge == ModernYsmBridge.INSTANCE && ModelProfileStore.get(player, bridge).headsetHandsOnly
                && !GeneralConfig.DISABLE_SELF_MODEL.get()
                && !ModelPreviewRenderer.isPreview() && !ModelPreviewRenderer.isExtraPlayer();
    }

    /** Hide the original only after both replacement meshes made it into this world's eye pass. */
    public static boolean active(LocalPlayer player) {
        return player != null && submittedPlayer == player && submittedEye.equals(VrHeadHide.currentPassName())
                && !ModelPreviewRenderer.isPreview() && !ModelPreviewRenderer.isExtraPlayer();
    }

    public static void drawWorld(LocalPlayer player, PoseStack stack, Vec3 camera, MultiBufferSource buffers, boolean afterEntities) {
        if (player == null || !supportsMode(VrBodyConfig.trackingMode)) return;
        String eye = VrHeadHide.currentPassName();
        int bit = "LEFT".equals(eye) ? 1 : "RIGHT".equals(eye) ? 2 : 0;
        if (bit == 0 || (submittedPlayer == player && eye.equals(submittedEye))) return;
        if (!requested(player) || player.isInvisible()) {
            report(bit, eye, "inactive", 0, 0, afterEntities);
            return;
        }
        var cap = PlayerCapability.get(player).orElse(null);
        var shapes = pair(player);
        if (cap == null || shapes == null || shapes.left.isEmpty() || shapes.right.isEmpty()) {
            report(bit, eye, "mesh unavailable", 0, 0, afterEntities);
            return;
        }
        var pose = VRClientAPI.instance().getWorldRenderPose();
        var main = pose == null ? null : pose.getBodyPartData(VRBodyPart.MAIN_HAND);
        var off = pose == null ? null : pose.getBodyPartData(VRBodyPart.OFF_HAND);
        if (main == null || off == null) {
            report(bit, eye, "controllers unavailable", 0, 0, afterEntities);
            return;
        }
        var left = pose.isLeftHanded() ? main : off;
        var right = pose.isLeftHanded() ? off : main;
        Vec3 lp = left.getPos(), rp = right.getPos();
        Quaternionfc lq = left.getRotation(), rq = right.getRotation();
        var override = ModelProfileStore.modelScaleOverride(player, ModernYsmBridge.INSTANCE);
        float size = override == null ? VrBodyConfig.modelScale : override;
        float width = size * cap.getHeightScale(), height = size * cap.getWidthScale();
        if (!validPose(lp, lq) || !validPose(rp, rq) || !Float.isFinite(width + height) || Math.min(width, height) <= 0) {
            report(bit, eye, "invalid pose or scale", 0, 0, afterEntities);
            return;
        }
        var type = RenderType.entityTranslucent(cap.getTextureLocation());
        var consumer = buffers.getBuffer(type);
        drawOne(stack, camera, lp, lq, width, height, shapes.left, consumer, LevelRenderer.getLightColor(player.level(), BlockPos.containing(lp)));
        drawOne(stack, camera, rp, rq, width, height, shapes.right, consumer, LevelRenderer.getLightColor(player.level(), BlockPos.containing(rp)));
        if (afterEntities && buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(type);
        submittedPlayer = player;
        submittedEye = eye;
        report(bit, eye, "submitted", shapes.left.size(), shapes.right.size(), afterEntities);
    }

    static boolean validPose(Vec3 p, Quaternionfc q) {
        return p != null && Double.isFinite(p.lengthSqr()) && q != null && Float.isFinite(q.lengthSquared())
                && q.lengthSquared() > 1e-8f;
    }

    static Matrix4f modelView(Matrix4fc view, Vec3 camera, Vec3 position, Quaternionfc rotation, float width, float height) {
        Vec3 relative = position.subtract(camera);
        return new Matrix4f(view).translate((float) relative.x, (float) relative.y, (float) relative.z)
                .rotate(new Quaternionf(rotation).normalize()).rotateX((float)(Math.PI / 2)).scale(width, height, width);
    }

    private static void drawOne(PoseStack stack, Vec3 camera, Vec3 position, Quaternionfc rotation,
                                float width, float height, List<DetachedHandMesh.Face> faces,
                                VertexConsumer consumer, int light) {
        var transform = modelView(stack.last().pose(), camera, position, rotation, width, height);
        var normals = transform.normal(new Matrix3f());
        var normal = new Vector3f();
        for (var face : faces) {
            var q = face.quad();
            int packedLight = face.glow() ? LightTexture.FULL_BRIGHT : light;
            normals.transform(normal.set(q.normal));
            if (normal.lengthSquared() > 0) normal.normalize();
            for (int v = 0; v < 4; v++) {
                consumer.vertex(transform, q.positions[3*v], q.positions[3*v+1], q.positions[3*v+2])
                        .color(255, 255, 255, 255).uv(q.uvs[2*v], q.uvs[2*v+1])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight)
                        .normal(normal.x, normal.y, normal.z).endVertex();
            }
        }
    }

    private static void report(int bit, String eye, String result, int left, int right, boolean afterEntities) {
        if ((verifyEyes & bit) != 0 && System.nanoTime() < verifyUntil) {
            verifyEyes &= ~bit;
            YsmVrMod.LOGGER.info("[ysmvr][verify] detachedHands eye={} result={} leftFaces={} rightFaces={} stage={}",
                    eye, result, left, right, afterEntities ? "after_entities" : "local_entity");
        }
    }
}
