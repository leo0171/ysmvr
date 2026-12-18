package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.joml.Vector3f;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRBodyPartData;
import org.vivecraft.api.data.VRPose;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端调试指令：手动驱动骨骼、观察模型与 VR 状态。通过 {@link ActiveBridge}
 * 访问 YSM，同时支持官方 3.0 与 ModernYSM 2.6.x。
 * <pre>
 * /ysmvr bone &lt;name&gt; rot &lt;rx&gt; &lt;ry&gt; &lt;rz&gt;     设置骨骼旋转（度，模型空间）
 * /ysmvr bone &lt;name&gt; pos &lt;x&gt; &lt;y&gt; &lt;z&gt;      设置骨骼位置（模型单位，1 格 = 16）
 * /ysmvr bone &lt;name&gt; scale &lt;x&gt; &lt;y&gt; &lt;z&gt;   设置骨骼缩放
 * /ysmvr bones                              列出当前模型骨骼
 * /ysmvr clear [&lt;name&gt;]                     清除覆盖
 * /ysmvr head &lt;pitch&gt; &lt;yaw&gt;                快捷设置 Head 骨骼旋转（度）
 * /ysmvr vr &lt;on|off&gt;                        Vivecraft 追踪开关
 * /ysmvr view [on|off]                      视角绑定开关（把 VR 第一人称视角粘到模型头部）
 * /ysmvr view pos &lt;x&gt; &lt;y&gt; &lt;z&gt;             视角位置偏移（米，模型坐标系）
 * /ysmvr view head &lt;bone&gt;                  视角绑定的头部骨骼（留空靠 GUI）
 * /ysmvr calibrate [auto|gui]               姿势校准（auto=按当前姿势立即多帧自动校准；gui=纸娃娃引导）
 * /ysmvr armtune                            手臂偏移手动微调 GUI（左/右臂 X/Y/Z Δ，实时保存）
 * /ysmvr scale [on|off]                     玩家身高适配（跟随 YSM 模型高度；gui 打开大小设置界面）
 * /ysmvr size [倍率]                        玩家大小（0.10–5.00，只改玩家世界身高，不影响 YSM 模型）
 * /ysmvr modelsize [倍率]                   模型强制大小倍率（主根骨骼缩放，0.10–5.00，所有模型含小酒狐）
 * /ysmvr modelpos [x y z|reset]             模型整体位置偏移（模型单位；修某些模型整体偏后）
 * /ysmvr profile [gui|reset|main &lt;骨&gt;|off &lt;骨&gt;] 单模型适配（按模型 id 存位置偏移与手臂骨骼）
 * /ysmvr hidehead [on|off]                  第一人称隐藏头部（第三人称/他人仍可见）
 * /ysmvr hidesneak [on|off]                 潜行移动时头显内隐藏本地 YSM 模型（默认开启）
 * /ysmvr pausemove [on|off]                 移动时暂停上半身动画，Head 表情/耳朵保留（默认开启）
 * /ysmvr pausehold [on|off]                 手持武器/物品时暂停上半身（含 TACZ，默认开启）
 * /ysmvr pauselower [on|off]                手持武器/物品时暂停下半身 Y 轴旋转（默认开启）
 * /ysmvr pausetacz [on|off]                 手持 TACZ 枪械时暂停手部动画（默认开启）
 * /ysmvr hidehands [on|off]                 VR 中隐藏 YSM 独立第一人称手臂模型（默认开启）
 * /ysmvr dumpbones                          导出当前模型骨骼名/父级/枢轴到 config（排查手不跟随）
 * /ysmvr vrcopy [on|off]                    原版姿态复制（原版 VR 模型肢体 IK → YSM 骨骼）
 * /ysmvr freeze [on|off]                    动画冻结（非驱动骨骼锁定在绑定姿态）
 * /ysmvr moveanim [on|off]                  移动动画（行走时身体播放 YSM walk，手臂/头部仍 VR 驱动）
 * /ysmvr attackanim [on|off]                攻击动画（挥击时其余骨骼播放 YSM 挥击，头部仍跟 HMD）
 * /ysmvr animdiag                           动画/骨骼诊断（酒狐坐骑/边框/控制器当前动画）
 * /ysmvr handpos [on|off]                   手部位置追踪（骨骼分离：手停留控制器位置）
 * /ysmvr handalign [on|off]                 手持物品自动对齐（YSM 手部锚点 → 原版 VR 物品锚点，默认开）
 * /ysmvr mode [auto|simple|extended]        追踪默认绑定模式（手动锁定或自动检测）
 * /ysmvr debug [on|off]                     数值调试日志（原版角度/store 值/位置复制）
 * /ysmvr headyaw <deg>                     头部恒定 yaw 补偿（度，矫正模型头 90° 几何偏差）
 * /ysmvr status                             状态信息
 * /ysmvr gui                              打开骨骼查看器（拖拽旋转模型）
 * /ysmvr main                             打开总设置 GUI
 * /ysmvr quick                            打开快速设置
 * /ysmvr face                             正面检视（固定正面视角 + 头部角度诊断）
 * /ysmvr sim gui                          独立桌面模拟器，不接管 VR 姿态或校准
 * </pre>
 */
public final class YsmVrCommands {
    private static final String ROOT = "ysmvr";

    private static final SuggestionProvider<CommandSourceStack> BONE_NAMES =
            (source, builder) -> {
                var player = Minecraft.getInstance().player;
                var bridge = ActiveBridge.get();
                if (player == null || bridge == null) {
                    return Suggestions.empty();
                }
                return SharedSuggestionProvider.suggest(bridge.listBones(player), builder);
            };

    private YsmVrCommands() {
    }

    /** YSM 不可用时的占位指令，给出明确反馈。 */
    public static void registerPlaceholder(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(ROOT)
                .executes(ctx -> {
                    ctx.getSource().sendFailure(
                            Component.literal(tr("ysmvr.command.no_supported_ysm_3_0_or_modernysm")));
                    return 0;
                }));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // 不加 requires：指令始终可见，处理器内部判空并给出明确反馈
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(ROOT);

        root.then(Commands.literal("bone")
                .then(Commands.argument("name", StringArgumentType.word())
                        .suggests(BONE_NAMES)
                        .then(Commands.literal("rot")
                                .then(Commands.argument("rx", FloatArgumentType.floatArg())
                                        .then(Commands.argument("ry", FloatArgumentType.floatArg())
                                                .then(Commands.argument("rz", FloatArgumentType.floatArg())
                                                        .executes(ctx -> {
                                                            var name = StringArgumentType.getString(ctx, "name");
                                                            float rx = FloatArgumentType.getFloat(ctx, "rx");
                                                            float ry = FloatArgumentType.getFloat(ctx, "ry");
                                                            float rz = FloatArgumentType.getFloat(ctx, "rz");
                                                            return setBoneRot(ctx.getSource(), name, rx, ry, rz);
                                                        })))))
                        .then(Commands.literal("pos")
                                .then(Commands.argument("x", FloatArgumentType.floatArg())
                                        .then(Commands.argument("y", FloatArgumentType.floatArg())
                                                .then(Commands.argument("z", FloatArgumentType.floatArg())
                                                        .executes(ctx -> {
                                                            var name = StringArgumentType.getString(ctx, "name");
                                                            float x = FloatArgumentType.getFloat(ctx, "x");
                                                            float y = FloatArgumentType.getFloat(ctx, "y");
                                                            float z = FloatArgumentType.getFloat(ctx, "z");
                                                            return setBonePos(ctx.getSource(), name, x, y, z);
                                                        })))))
                        .then(Commands.literal("scale")
                                .then(Commands.argument("x", FloatArgumentType.floatArg())
                                        .then(Commands.argument("y", FloatArgumentType.floatArg())
                                                .then(Commands.argument("z", FloatArgumentType.floatArg())
                                                        .executes(ctx -> {
                                                            var name = StringArgumentType.getString(ctx, "name");
                                                            float x = FloatArgumentType.getFloat(ctx, "x");
                                                            float y = FloatArgumentType.getFloat(ctx, "y");
                                                            float z = FloatArgumentType.getFloat(ctx, "z");
                                                            return setBoneScale(ctx.getSource(), name, x, y, z);
                                                        })))))));

        root.then(Commands.literal("bones").executes(ctx -> listBones(ctx.getSource())));

        root.then(Commands.literal("bodyframe")
                .then(Commands.literal("mode")
                        .then(Commands.argument("mode", IntegerArgumentType.integer(0, 3))
                                .executes(ctx -> {
                                    int m = IntegerArgumentType.getInteger(ctx, "mode");
                                    VrBodyFrame.setMode(m);
                                    ctx.getSource().sendSuccess(() -> Component.literal("bodyframe mode=" + m), false);
                                    return 1;
                                })))
                .then(Commands.literal("roll")
                        .then(Commands.argument("flip", IntegerArgumentType.integer(0, 1))
                                .executes(ctx -> {
                                    boolean f = IntegerArgumentType.getInteger(ctx, "flip") != 0;
                                    VrBodyFrame.setRollFlip(f);
                                    ctx.getSource().sendSuccess(() -> Component.literal("bodyframe rollFlip=" + f), false);
                                    return 1;
                                })))
                .then(Commands.literal("yaw")
                        .then(Commands.argument("flip", IntegerArgumentType.integer(0, 1))
                                .executes(ctx -> {
                                    boolean f = IntegerArgumentType.getInteger(ctx, "flip") != 0;
                                    VrBodyFrame.setYawFlip(f);
                                    ctx.getSource().sendSuccess(() -> Component.literal("bodyframe yawFlip=" + f), false);
                                    return 1;
                                })))
                .then(Commands.literal("yoff")
                        .then(Commands.argument("meters", DoubleArgumentType.doubleArg(-5.0, 5.0))
                                .executes(ctx -> {
                                    double y = DoubleArgumentType.getDouble(ctx, "meters");
                                    VrBodyFrame.setYOffset((float) y);
                                    ctx.getSource().sendSuccess(() -> Component.literal("bodyframe yOffset=" + y), false);
                                    return 1;
                                }))));

        root.then(verificationCommand());

        root.then(Commands.literal("clear")
                .executes(ctx -> {
                    var player = localPlayer(ctx.getSource());
                    var bridge = ActiveBridge.get();
                    if (player == null || bridge == null) {
                        return 0;
                    }
                    var store = bridge.store(player);
                    if (store != null) {
                        store.clearAll();
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.all_bone_overrides_cleared")), false);
                    return 1;
                })
                .then(Commands.argument("name", StringArgumentType.word())
                        .suggests(BONE_NAMES)
                        .executes(ctx -> {
                            var player = localPlayer(ctx.getSource());
                            var bridge = ActiveBridge.get();
                            if (player == null || bridge == null) {
                                return 0;
                            }
                            var name = StringArgumentType.getString(ctx, "name");
                            int pooled = bridge.resolveBone(player, name);
                            if (pooled < 0) {
                                ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.bone_not_found") + name));
                                return 0;
                            }
                            var store = bridge.store(player);
                            if (store != null) {
                                store.clear(pooled);
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.cleared_bone_override") + name), false);
                            return 1;
                        })));

        root.then(Commands.literal("head")
                .then(Commands.argument("pitch", FloatArgumentType.floatArg(-180, 180))
                        .then(Commands.argument("yaw", FloatArgumentType.floatArg(-180, 180))
                                .executes(ctx -> {
                                    float pitch = FloatArgumentType.getFloat(ctx, "pitch");
                                    float yaw = FloatArgumentType.getFloat(ctx, "yaw");
                                    return setBoneRot(ctx.getSource(), "Head", pitch, yaw, 0);
                                }))));

        root.then(Commands.literal("vr")
                .then(Commands.literal("on").executes(ctx -> {
                    ClientSetup.setTrackingEnabled(true);
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.vivecraft_tracking_enabled")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    ClientSetup.setTrackingEnabled(false);
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.vivecraft_tracking_off_manual_overrides_kept")), false);
                    return 1;
                })));

        root.then(Commands.literal("view")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.view_binding") + (VrViewConfig.enabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.lying_eyes") + (VrViewConfig.lyingEyesEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.offset") + VrViewConfig.offsetX + ", " + VrViewConfig.offsetY
                                    + ", " + VrViewConfig.offsetZ + tr("ysmvr.command.m")
                                    + tr("ysmvr.command.head_bone") + (VrViewConfig.headBone.isEmpty()
                                            ? tr("ysmvr.command.auto") + VrViewConfig.resolvedHeadBone() + ")"
                                            : VrViewConfig.headBone)), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrViewConfig.setEnabled(true);
                    VrViewConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.view_bound_enable_vivecraft_tracking")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrViewConfig.setEnabled(false);
                    VrViewConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.view_binding_disabled")), false);
                    return 1;
                }))
                .then(Commands.literal("lyingeyes")
                        .then(Commands.literal("on").executes(ctx -> setLyingEyes(ctx.getSource(), true)))
                        .then(Commands.literal("off").executes(ctx -> setLyingEyes(ctx.getSource(), false))))
                .then(Commands.literal("pos")
                        .then(Commands.argument("x", FloatArgumentType.floatArg())
                                .then(Commands.argument("y", FloatArgumentType.floatArg())
                                        .then(Commands.argument("z", FloatArgumentType.floatArg())
                                                .executes(ctx -> {
                                                    float x = FloatArgumentType.getFloat(ctx, "x");
                                                    float y = FloatArgumentType.getFloat(ctx, "y");
                                                    float z = FloatArgumentType.getFloat(ctx, "z");
                                                    VrViewConfig.setOffset(x, y, z);
                                                    VrViewConfig.save();
                                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                                            tr("ysmvr.command.view_offset") + x + ", " + y + ", " + z + tr("ysmvr.command.m")), false);
                                                    return 1;
                                                })))))
                .then(Commands.literal("head")
                        .then(Commands.argument("bone", StringArgumentType.word())
                                .suggests(BONE_NAMES)
                                .executes(ctx -> {
                                    String bone = StringArgumentType.getString(ctx, "bone");
                                    VrViewConfig.setHeadBone(bone);
                                    VrViewConfig.save();
                                    ctx.getSource().sendSuccess(
                                            () -> Component.literal(tr("ysmvr.command.head_bone_691") + bone), false);
                                    return 1;
                                }))));

        root.then(Commands.literal("calibrate")
                .executes(ctx -> {
                    if (!ModList.get().isLoaded("vivecraft")) {
                        ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.calibration_requires_vivecraft")));
                        return 0;
                    }
                    VrCalibration.request();
                    ctx.getSource().sendSuccess(() -> Component.literal(VrBodyConfig.calibrationStandingPose
                            ? tr("ysmvr.command.stand_naturally_arms_down_capture_in_about")
                            : tr("ysmvr.command.hold_a_t_pose_capture_in_about")), false);
                    return 1;
                })
                .then(Commands.literal("auto").executes(ctx -> {
                    if (!ModList.get().isLoaded("vivecraft")) {
                        ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.calibration_requires_vivecraft")));
                        return 0;
                    }
                    VrCalibration.requestAuto();
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.auto_calibration_averages_several_frames_to_set")), false);
                    return 1;
                }))
                .then(Commands.literal("gui").executes(ctx -> {
                    if (!ModList.get().isLoaded("vivecraft")) {
                        ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.calibration_requires_vivecraft")));
                        return 0;
                    }
                    var mc = Minecraft.getInstance();
                    mc.execute(() -> mc.setScreen(new CalibrationScreen()));
                    String poseName = VrBodyConfig.calibrationStandingPose ? tr("ysmvr.motion.relaxed_stance") : tr("ysmvr.calibrate.t_pose");
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.calibration_opened_target") + poseName
                                    + tr("ysmvr.command.auto_captures_now_start_waits_3_s")
                                    + tr("ysmvr.command.arm_tuning_is_available")), false);
                    return 1;
                })));

        root.then(Commands.literal("armtune")
                .executes(ctx -> {
                    var mc = Minecraft.getInstance();
                    mc.execute(() -> mc.setScreen(new ArmTuneScreen()));
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.arm_tuning_open_xyz_rotations_and_offsets")), false);
                    return 1;
                }));

        root.then(Commands.literal("scale")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.height_match") + (VrBodyConfig.scaleEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.player_size") + String.format("%.3fx", ModelProfileStore.effectivePlayerSize(localPlayer(ctx.getSource()), ActiveBridge.get()))
                                    + tr("ysmvr.command.player_only")
                                    + tr("ysmvr.command.model_size_ysmvr_modelsize_menu_ysmvr_scale")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setScaleEnabled(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.matching_model_height_vivecraft_tracking_required")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setScaleEnabled(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.height_match_off_player_scale_still_applies")), false);
                    return 1;
                }))
                .then(Commands.literal("gui").executes(ctx -> {
                    var player = localPlayer(ctx.getSource());
                    if (player == null) {
                        return 0;
                    }
                    if (!ModList.get().isLoaded("vivecraft")) {
                        ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.player_size_requires_vivecraft")));
                        return 0;
                    }
                    var mc = Minecraft.getInstance();
                    mc.execute(() -> mc.setScreen(new VrBindScreen(true)));
                    return 1;
                })));

        root.then(Commands.literal("size")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.player_size_707") + String.format("%.3fx", ModelProfileStore.effectivePlayerSize(localPlayer(ctx.getSource()), ActiveBridge.get()))
                                    + tr("ysmvr.command.player_only_height_match")
                                    + (VrBodyConfig.scaleEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.range") + VrBodyConfig.PLAYER_SIZE_MIN + "–" + VrBodyConfig.PLAYER_SIZE_MAX
                                    + tr("ysmvr.command.model_ysmvr_modelsize")
                                    + "GUI: /ysmvr scale gui）"), false);
                    return 1;
                })
                .then(Commands.argument("size", FloatArgumentType.floatArg(
                                VrBodyConfig.PLAYER_SIZE_MIN, VrBodyConfig.PLAYER_SIZE_MAX))
                        .executes(ctx -> {
                            float size = FloatArgumentType.getFloat(ctx, "size");
                            VrBodyConfig.setPlayerSize(size);
                            VrBodyConfig.save();
                            var local = localPlayer(ctx.getSource());
                            if (local != null && ActiveBridge.get() != null) {
                                ModelProfileStore.setPlayerSizeOverride(local, ActiveBridge.get(), size);
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    tr("ysmvr.command.player_size_set_to") + String.format("%.2fx", VrBodyConfig.playerSize)
                                            + tr("ysmvr.command.for_this_model")), false);
                            return 1;
                        })));

        root.then(Commands.literal("modelsize")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.model_scale") + String.format("%.2fx", VrBodyConfig.modelScale)
                                    + tr("ysmvr.command.range_714") + VrBodyConfig.MODEL_SCALE_MIN + "–" + VrBodyConfig.MODEL_SCALE_MAX
                                    + tr("ysmvr.command.root_bone_scale")
                                    + tr("ysmvr.command.height_follows_if_enabled")), false);
                    return 1;
                })
                .then(Commands.argument("size", FloatArgumentType.floatArg(
                                VrBodyConfig.MODEL_SCALE_MIN, VrBodyConfig.MODEL_SCALE_MAX))
                        .executes(ctx -> {
                            float size = FloatArgumentType.getFloat(ctx, "size");
                            VrBodyConfig.setModelScale(size);
                            VrBodyConfig.save();
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    tr("ysmvr.command.model_scale_set_to") + String.format("%.2fx", VrBodyConfig.modelScale)
                                            + (Math.abs(VrBodyConfig.modelScale - 1.0f) < 1.0e-3f
                                                    ? tr("ysmvr.command.original_scale_restored")
                                                    : tr("ysmvr.command.height_follows_if_enabled_719"))), false);
                            return 1;
                        })));

        root.then(Commands.literal("modelpos")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                            java.util.Locale.ROOT,
                            tr("ysmvr.command.offset_x_2f_y_2f_z_2f")
                                    + tr("ysmvr.command.relative_to_model_root"),
                            VrBodyConfig.modelOffsetX, VrBodyConfig.modelOffsetY,
                            VrBodyConfig.modelOffsetZ)), false);
                    return 1;
                })
                .then(Commands.literal("reset").executes(ctx -> {
                    VrBodyConfig.setModelOffset(0f, 0f, 0f);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.model_offset_reset")), false);
                    return 1;
                }))
                .then(Commands.argument("x", FloatArgumentType.floatArg(
                                VrBodyConfig.MODEL_OFFSET_MIN, VrBodyConfig.MODEL_OFFSET_MAX))
                        .then(Commands.argument("y", FloatArgumentType.floatArg(
                                        VrBodyConfig.MODEL_OFFSET_MIN, VrBodyConfig.MODEL_OFFSET_MAX))
                                .then(Commands.argument("z", FloatArgumentType.floatArg(
                                                VrBodyConfig.MODEL_OFFSET_MIN, VrBodyConfig.MODEL_OFFSET_MAX))
                                        .executes(ctx -> {
                                            float x = FloatArgumentType.getFloat(ctx, "x");
                                            float y = FloatArgumentType.getFloat(ctx, "y");
                                            float z = FloatArgumentType.getFloat(ctx, "z");
                                            VrBodyConfig.setModelOffset(x, y, z);
                                            VrBodyConfig.save();
                                            ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                                                    java.util.Locale.ROOT,
                                                    tr("ysmvr.command.model_offset_x_2f_y_2f_z"),
                                                    VrBodyConfig.modelOffsetX, VrBodyConfig.modelOffsetY,
                                                    VrBodyConfig.modelOffsetZ)), false);
                                            return 1;
                                        })))));

        root.then(Commands.literal("profile")
                .executes(ctx -> {
                    var player = localPlayer(ctx.getSource());
                    if (player == null) {
                        return 0;
                    }
                    var bridge = ActiveBridge.get();
                    String key = ModelProfileStore.currentKey(player, bridge);
                    var p = ModelProfileStore.getByKey(key);
                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                            java.util.Locale.ROOT,
                            tr("ysmvr.command.model_s_offset_1f_1f_1f_main")
                                    + tr("ysmvr.command.open_ysmvr_profile_gui"),
                            key, p.offsetX, p.offsetY, p.offsetZ,
                            p.mainArmBone.isEmpty() ? tr("ysmvr.profile.auto") : p.mainArmBone,
                            p.offArmBone.isEmpty() ? tr("ysmvr.profile.auto") : p.offArmBone)), false);
                    return 1;
                })
                .then(Commands.literal("gui").executes(ctx -> {
                    var mc = Minecraft.getInstance();
                    mc.execute(() -> mc.setScreen(new ModelProfileScreen()));
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.model_fit_opened_adjust_offsets_and_hand")), false);
                    return 1;
                }))
                .then(Commands.literal("reset").executes(ctx -> {
                    var player = localPlayer(ctx.getSource());
                    if (player == null) {
                        return 0;
                    }
                    ModelProfileStore.reset(player, ActiveBridge.get());
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.model_fit_reset")), false);
                    return 1;
                }))
                .then(Commands.literal("clearscale").executes(ctx -> {
                    var player = localPlayer(ctx.getSource());
                    if (player == null) {
                        return 0;
                    }
                    var bridge = ActiveBridge.get();
                    ModelProfileStore.setModelScaleOverride(player, bridge, null);
                    ModelProfileStore.setPlayerSizeOverride(player, bridge, null);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.model_and_player_sizes_now_use_global")), false);
                    return 1;
                }))
                .then(Commands.literal("anim")
                        .then(Commands.literal("clear").executes(ctx -> {
                            var player = localPlayer(ctx.getSource());
                            if (player == null) {
                                return 0;
                            }
                            ModelProfileStore.clearAnimationOffset(player, ActiveBridge.get());
                            ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.animation_offset_cleared")), false);
                            return 1;
                        }))
                        .then(Commands.argument("x", FloatArgumentType.floatArg(
                                        VrBodyConfig.MODEL_OFFSET_MIN, VrBodyConfig.MODEL_OFFSET_MAX))
                                .then(Commands.argument("y", FloatArgumentType.floatArg(
                                                VrBodyConfig.MODEL_OFFSET_MIN, VrBodyConfig.MODEL_OFFSET_MAX))
                                        .then(Commands.argument("z", FloatArgumentType.floatArg(
                                                        VrBodyConfig.MODEL_OFFSET_MIN, VrBodyConfig.MODEL_OFFSET_MAX))
                                                .executes(ctx -> {
                                                    var player = localPlayer(ctx.getSource());
                                                    if (player == null) {
                                                        return 0;
                                                    }
                                                    float ax = FloatArgumentType.getFloat(ctx, "x");
                                                    float ay = FloatArgumentType.getFloat(ctx, "y");
                                                    float az = FloatArgumentType.getFloat(ctx, "z");
                                                    ModelProfileStore.setAnimationOffset(player, ActiveBridge.get(),
                                                            ax, ay, az);
                                                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                                                            java.util.Locale.ROOT,
                                                            tr("ysmvr.command.animation_offset_1f_1f_1f"),
                                                            ax, ay, az)), false);
                                                    return 1;
                                                })))))
                .then(Commands.literal("main")
                        .then(Commands.argument("bone", com.mojang.brigadier.arguments.StringArgumentType.string())
                                .executes(ctx -> {
                                    var player = localPlayer(ctx.getSource());
                                    if (player == null) {
                                        return 0;
                                    }
                                    var bridge = ActiveBridge.get();
                                    var p = ModelProfileStore.get(player, bridge);
                                    ModelProfileStore.setArmBones(player, bridge,
                                            com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "bone"),
                                            p.offArmBone);
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            tr("ysmvr.command.main_hand_bone") + com.mojang.brigadier.arguments.StringArgumentType
                                                    .getString(ctx, "bone")), false);
                                    return 1;
                                })))
                .then(Commands.literal("off")
                        .then(Commands.argument("bone", com.mojang.brigadier.arguments.StringArgumentType.string())
                                .executes(ctx -> {
                                    var player = localPlayer(ctx.getSource());
                                    if (player == null) {
                                        return 0;
                                    }
                                    var bridge = ActiveBridge.get();
                                    var p = ModelProfileStore.get(player, bridge);
                                    ModelProfileStore.setArmBones(player, bridge,
                                            p.mainArmBone,
                                            com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "bone"));
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            tr("ysmvr.command.off_hand_bone") + com.mojang.brigadier.arguments.StringArgumentType
                                                    .getString(ctx, "bone")), false);
                                    return 1;
                                }))));

        root.then(Commands.literal("hidehead")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.hide_head") + (VrBodyConfig.hideHeadEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.first_person_only")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setHideHeadEnabled(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.hide_head_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setHideHeadEnabled(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.hide_head_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("hidesneak")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.hide_on_sneak_move") + (VrBodyConfig.hideModelSneakMoving ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.hmd_only_mirror_unchanged")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setHideModelSneakMoving(true);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.hide_on_sneak_move_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setHideModelSneakMoving(false);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.hide_on_sneak_move_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("pausemove")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.torso_on_move") + (VrBodyConfig.pauseUpperBodyOnMove ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.root_to_upperbody_locked_at_zero_face")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setPauseUpperBodyOnMove(true);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.torso_on_move_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setPauseUpperBodyOnMove(false);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.torso_on_move_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("pausehold")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.torso_with_item")
                                    + (VrBodyConfig.pauseUpperBodyOnHold ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.includes_tacz_hold_mainhand")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setPauseUpperBodyOnHold(true);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.torso_with_item_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setPauseUpperBodyOnHold(false);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.torso_with_item_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("pauselower")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.lower_y_with_item")
                                    + (VrBodyConfig.pauseLowerBodyOnHold ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.legs_feet_and_downbody_locked_at_zero")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setPauseLowerBodyOnHold(true);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.lower_y_with_item_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setPauseLowerBodyOnHold(false);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.lower_y_with_item_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("pausetacz")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.pause_tacz_hands")
                                    + (VrBodyConfig.pauseTaczHandAnimations ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.tacz_guns_lock_hand_rotation")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setPauseTaczHandAnimations(true);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.pause_tacz_hands_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setPauseTaczHandAnimations(false);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.pause_tacz_hands_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("hidehands")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.hide_ysm_hands_in_vr")
                                    + (VrBodyConfig.hideYsmFirstPersonArms ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.off_may_show_extra_arm_json_hands")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setHideYsmFirstPersonArms(true);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.hide_ysm_hands_in_vr_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setHideYsmFirstPersonArms(false);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.hide_ysm_hands_in_vr_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("dumpbones").executes(ctx -> {
            var player = localPlayer(ctx.getSource());
            if (player == null) {
                return 0;
            }
            var bridge = ActiveBridge.get();
            String key = ModelProfileStore.currentKey(player, bridge);
            StringBuilder sb = new StringBuilder();
            sb.append("# ysmvr bone dump\n");
            sb.append("# model=").append(key).append('\n');
            sb.append("# name\tparent\tpivotX\tpivotY\tpivotZ\n");
            var bones = bridge.listBones(player);
            for (String name : bones) {
                if (name == null) {
                    continue;
                }
                String parent = bridge.getParentBoneName(player, name);
                float[] pivot = bridge.getBonePivot(player, name);
                sb.append(name).append('\t')
                        .append(parent == null ? "" : parent).append('\t')
                        .append(pivot == null ? "" : String.format(java.util.Locale.ROOT,
                                "%.3f\t%.3f\t%.3f", pivot[0], pivot[1], pivot[2]))
                        .append('\n');
            }
            String safe = key.replaceAll("[^A-Za-z0-9._-]", "_");
            var path = net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get()
                    .resolve("ysmvr-bones-" + safe + ".txt");
            try {
                java.nio.file.Files.writeString(path, sb.toString(),
                        java.nio.charset.StandardCharsets.UTF_8);
                ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.bones_exported") + path), false);
            } catch (Exception e) {
                YsmVrMod.LOGGER.warn("[ysmvr] 骨骼导出失败", e);
                ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.bone_export_failed") + e.getMessage()));
            }
            return 1;
        }));

        root.then(Commands.literal("hotbar")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.hotbar_on_top") + (VrBodyConfig.hotbarOverModel ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.draw_hotbar_over_model_without_depth_testing")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setHotbarOverModel(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.hotbar_on_top_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setHotbarOverModel(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.hotbar_on_top_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("vrcopy")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.copy_vanilla_pose") + (VrBodyConfig.vanillaCopyEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.copy_vanilla_vr_limb_ik_to_ysm")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setVanillaCopyEnabled(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.copy_vanilla_pose_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setVanillaCopyEnabled(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.copy_vanilla_pose_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("freeze")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.freeze_animations") + (VrBodyConfig.freezeModelAnimations ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.idle_bones_keep_bind_pose_see_moveanim")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setFreezeModelAnimations(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.freeze_animations_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setFreezeModelAnimations(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.freeze_animations_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("moveanim")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.move_animation")
                                    + (VrBodyConfig.moveAnimationEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.on_ysm_walks_vr_drives_head_and")
                                    + tr("ysmvr.command.off_idle_bones_freeze")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setMoveAnimationEnabled(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.move_animation_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setMoveAnimationEnabled(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.move_animation_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("attackanim")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.attack_animation") + (VrBodyConfig.attackAnimationEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.on_ysm_swings_head_follows_hmd")
                                    + tr("ysmvr.command.off_vr_pose_overrides_swings")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setAttackAnimationEnabled(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.attack_animation_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setAttackAnimationEnabled(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.attack_animation_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("animdiag")
                .executes(ctx -> {
                    var player = localPlayer(ctx.getSource());
                    if (player == null) {
                        return 0;
                    }
                    var bridge = ActiveBridge.get();
                    if (bridge == null) {
                        ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.ysm_bridge_unavailable")));
                        return 0;
                    }
                    java.util.List<String> lines = new java.util.ArrayList<>();
                    lines.add(tr("ysmvr.command.ysmvr_animation_diagnostics"));
                    lines.addAll(bridge.animationDiagnostics(player));
                    lines.add(tr("ysmvr.command.wheel_animation") + bridge.isPlayingYsmAnimation(player));
                    ctx.getSource().sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
                    return 1;
                }));

        root.then(Commands.literal("handpos")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.track_hands") + (VrBodyConfig.handPositionTracking ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.hands_stay_with_controllers_when_turning")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setHandPositionTracking(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.track_hands_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setHandPositionTracking(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.track_hands_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("handalign")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.align_held_items") + (VrBodyConfig.handItemAlign ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.ysm_handlocator_vr_item_anchor")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setHandItemAlign(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.align_held_items_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setHandItemAlign(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.align_held_items_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("mode")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.main.tracking") + (VrBindings.modeAuto() ? tr("ysmvr.tracking.auto_detect")
                                    : VrBindings.mode() + tr("ysmvr.command.manual"))
                                    + tr("ysmvr.command.simple_manual_grip_arm_foot_thigh")
                                    + tr("ysmvr.command.extended_manual_grip_forearm_foot_shin_elbow")), false);
                    return 1;
                })
                .then(Commands.literal("auto").executes(ctx -> {
                    VrBindings.setAuto();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.tracking_auto_detect")), false);
                    return 1;
                }))
                .then(Commands.literal("simple").executes(ctx -> {
                    VrBindings.setManualMode(VrBindings.Mode.SIMPLE);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.tracking_simple_manual")), false);
                    return 1;
                }))
                .then(Commands.literal("extended").executes(ctx -> {
                    VrBindings.setManualMode(VrBindings.Mode.EXTENDED);
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.tracking_extended_manual")), false);
                    return 1;
                })));

        root.then(Commands.literal("debug")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.debug_log") + (VrBodyConfig.debugLog ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                                    + tr("ysmvr.command.rate_limited_angles_matrices_store_and_position")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    VrBodyConfig.setDebugLog(true);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal(tr("ysmvr.command.debug_log_on_latest_log_ysmvr_debug")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrBodyConfig.setDebugLog(false);
                    VrBodyConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.debug_log_off")), false);
                    return 1;
                })));

        root.then(Commands.literal("status").executes(ctx -> status(ctx.getSource())));

        root.then(Commands.literal("headyaw")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.head_yaw_offset") + VrBodyConfig.headYawOffset + "°"
                                    + tr("ysmvr.command.for_a_quarter_turn_use_90_or")), false);
                    return 1;
                })
                .then(Commands.argument("deg", FloatArgumentType.floatArg())
                        .executes(ctx -> {
                            float deg = FloatArgumentType.getFloat(ctx, "deg");
                            VrBodyConfig.setHeadYawOffset(deg);
                            VrBodyConfig.save();
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal(
                                            tr("ysmvr.command.head_yaw_offset_808") + deg + tr("ysmvr.command.local_head_yaw")),
                                    false);
                            return 1;
                        })));

        root.then(Commands.literal("headroll")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            tr("ysmvr.command.head_roll_offset") + VrBodyConfig.headRollOffset + "°"
                                    + tr("ysmvr.command.local_head_rz_usually_0")), false);
                    return 1;
                })
                .then(Commands.argument("deg", FloatArgumentType.floatArg())
                        .executes(ctx -> {
                            float deg = FloatArgumentType.getFloat(ctx, "deg");
                            VrBodyConfig.setHeadRollOffset(deg);
                            VrBodyConfig.save();
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal(
                                            tr("ysmvr.command.head_roll_offset_812") + deg + tr("ysmvr.command.local_head_roll_rz")),
                                    false);
                            return 1;
                        })));

        root.then(Commands.literal("quick").executes(ctx -> {
            if (localPlayer(ctx.getSource()) == null) return 0;
            var mc = Minecraft.getInstance();
            mc.execute(() -> QuickSetup.open(mc, false));
            return 1;
        }));

        root.then(Commands.literal("main").executes(ctx -> {
            var mc = Minecraft.getInstance();
            mc.execute(() -> mc.setScreen(new YsmVrMainScreen()));
            ctx.getSource().sendSuccess(() -> Component.literal(
                    tr("ysmvr.command.ysm_vr_settings_opened")), false);
            return 1;
        }));

        root.then(Commands.literal("gui").executes(ctx -> {
            var player = localPlayer(ctx.getSource());
            if (player == null || ActiveBridge.get() == null) {
                return 0;
            }
            var mc = Minecraft.getInstance();
            mc.execute(() -> mc.setScreen(new BoneViewerScreen()));
            return 1;
        }));

        root.then(Commands.literal("face").executes(ctx -> {
            var player = localPlayer(ctx.getSource());
            if (player == null || ActiveBridge.get() == null) {
                return 0;
            }
            var mc = Minecraft.getInstance();
            mc.execute(() -> mc.setScreen(new FaceInspectScreen()));
            return 1;
        }));

        root.then(Commands.literal("sim")
                .then(Commands.literal("gui").executes(ctx -> {
                    if (localPlayer(ctx.getSource()) == null) return 0;
                    var mc = Minecraft.getInstance();
                    mc.execute(() -> mc.setScreen(new MotionLabScreen()));
                    return 1;
                }))
                .then(Commands.literal("on").executes(ctx -> {
                    VrSimulator.setEnabled(true);
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.ysmvr_simulation_on")), false);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    VrSimulator.setEnabled(false);
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.ysmvr_simulation_off")), false);
                    return 1;
                }))
                .then(Commands.literal("reset").executes(ctx -> {
                    VrSimulator.reset();
                    ctx.getSource().sendSuccess(() -> Component.literal(tr("ysmvr.command.ysmvr_simulation_reset")), false);
                    return 1;
                }))
                .then(Commands.literal("status").executes(ctx -> {
                    VrSimulator.printStatus(ctx.getSource());
                    return 1;
                }))
                .then(Commands.literal("head")
                        .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("y", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                                .then(Commands.argument("pitch", DoubleArgumentType.doubleArg())
                                                        .then(Commands.argument("yaw", DoubleArgumentType.doubleArg())
                                                                .then(Commands.argument("roll", DoubleArgumentType.doubleArg())
                                                                        .executes(ctx -> {
                                                                            double x = DoubleArgumentType.getDouble(ctx, "x");
                                                                            double y = DoubleArgumentType.getDouble(ctx, "y");
                                                                            double z = DoubleArgumentType.getDouble(ctx, "z");
                                                                            double pitch = DoubleArgumentType.getDouble(ctx, "pitch");
                                                                            double yaw = DoubleArgumentType.getDouble(ctx, "yaw");
                                                                            double roll = DoubleArgumentType.getDouble(ctx, "roll");
                                                                            VrSimulator.setHead(x, y, z, pitch, yaw, roll);
                                                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                                                    String.format(tr("ysmvr.command.ysmvr_simulation_head_pos_2f_2f_2f"), x, y, z, pitch, yaw, roll)), false);
                                                                            return 1;
                                                                        }))))))))
                .then(Commands.literal("hand")
                        .then(Commands.argument("side", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    builder.suggest("main");
                                    builder.suggest("off");
                                    return builder.buildFuture();
                                })
                                .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("y", DoubleArgumentType.doubleArg())
                                                .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                                        .then(Commands.argument("pitch", DoubleArgumentType.doubleArg())
                                                                .then(Commands.argument("yaw", DoubleArgumentType.doubleArg())
                                                                        .then(Commands.argument("roll", DoubleArgumentType.doubleArg())
                                                                                .executes(ctx -> {
                                                                                    String side = StringArgumentType.getString(ctx, "side");
                                                                                    boolean main = side.equalsIgnoreCase("main");
                                                                                    double x = DoubleArgumentType.getDouble(ctx, "x");
                                                                                    double y = DoubleArgumentType.getDouble(ctx, "y");
                                                                                    double z = DoubleArgumentType.getDouble(ctx, "z");
                                                                                    double pitch = DoubleArgumentType.getDouble(ctx, "pitch");
                                                                                    double yaw = DoubleArgumentType.getDouble(ctx, "yaw");
                                                                                    double roll = DoubleArgumentType.getDouble(ctx, "roll");
                                                                                    VrSimulator.setHand(main, x, y, z, pitch, yaw, roll);
                                                                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                                                                            String.format(tr("ysmvr.command.ysmvr_simulation_s_pos_2f_2f_2f"),
                                                                                                    main ? tr("ysmvr.lab.m") : tr("ysmvr.command.off_hand"), x, y, z, pitch, yaw, roll)), false);
                                                                                    return 1;
                                                                                })))))))))
                .then(Commands.literal("preset")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    builder.suggest("tpose");
                                    builder.suggest("forward");
                                    builder.suggest("up");
                                    builder.suggest("clap");
                                    builder.suggest("idle");
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "name").toLowerCase();
                                    switch (name) {
                                        case "idle":
                                            VrSimulator.setHead(0, 1.6, 0, 0, 0, 0);
                                            VrSimulator.setHand(true, 0.3, 1.2, 0.2, 0, 0, 0);
                                            VrSimulator.setHand(false, -0.3, 1.2, 0.2, 0, 0, 0);
                                            break;
                                        case "tpose":
                                            VrSimulator.setHead(0, 1.6, 0, 0, 0, 0);
                                            VrSimulator.setHand(true, 0.8, 1.4, 0, 0, 90, 0);
                                            VrSimulator.setHand(false, -0.8, 1.4, 0, 0, -90, 0);
                                            break;
                                        case "forward":
                                            VrSimulator.setHead(0, 1.6, 0, 0, 0, 0);
                                            VrSimulator.setHand(true, 0.3, 1.4, 0.6, 0, 0, 0);
                                            VrSimulator.setHand(false, -0.3, 1.4, 0.6, 0, 0, 0);
                                            break;
                                        case "up":
                                            VrSimulator.setHead(0, 1.6, 0, 0, 0, 0);
                                            VrSimulator.setHand(true, 0.2, 2.2, 0, 0, 0, 0);
                                            VrSimulator.setHand(false, -0.2, 2.2, 0, 0, 0, 0);
                                            break;
                                        case "clap":
                                            // 双手胸前相合：右手 yaw=0、左手 yaw=180° 使掌心参考相对
                                            VrSimulator.setHead(0, 1.6, 0, 0, 0, 0);
                                            VrSimulator.setHand(true, 0.06, 1.35, 0.35, 0, 0, 0);
                                            VrSimulator.setHand(false, -0.06, 1.35, 0.35, 0, 180, 0);
                                            break;
                                        default:
                                            ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.unknown_preset") + name));
                                            return 0;
                                    }
                                    VrSimulator.setEnabled(true);
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            tr("ysmvr.command.ysmvr_loaded_simulation_preset") + name), false);
                                    return 1;
                                }))));

        root.then(Commands.literal("bind").executes(ctx -> {
            var player = localPlayer(ctx.getSource());
            if (player == null || ActiveBridge.get() == null) {
                return 0;
            }
            if (!ModList.get().isLoaded("vivecraft")) {
                ctx.getSource().sendFailure(Component.literal(tr("ysmvr.command.bindings_require_vivecraft")));
                return 0;
            }
            var mc = Minecraft.getInstance();
            mc.execute(() -> mc.setScreen(new VrBindScreen()));
            return 1;
        }));

        dispatcher.register(root);
    }

    private static int setBoneRot(CommandSourceStack source, String name, float rx, float ry, float rz) {
        var player = localPlayer(source);
        if (player == null) {
            return 0;
        }
        var bridge = ActiveBridge.get();
        if (bridge == null) {
            return 0;
        }
        int pooled = bridge.resolveBone(player, name);
        if (pooled < 0) {
            source.sendFailure(Component.literal(tr("ysmvr.command.bone_not_found") + name));
            return 0;
        }
        var store = bridge.store(player);
        if (store != null) {
            store.setRotation(pooled, (float) Math.toRadians(rx), (float) Math.toRadians(ry), (float) Math.toRadians(rz));
        }
        source.sendSuccess(() -> Component.literal(
                tr("ysmvr.command.bone") + name + tr("ysmvr.command.rotation") + rx + "°, " + ry + "°, " + rz + "°)"), false);
        return 1;
    }

    private static int setBonePos(CommandSourceStack source, String name, float x, float y, float z) {
        var player = localPlayer(source);
        if (player == null) {
            return 0;
        }
        var bridge = ActiveBridge.get();
        if (bridge == null) {
            return 0;
        }
        int pooled = bridge.resolveBone(player, name);
        if (pooled < 0) {
            source.sendFailure(Component.literal(tr("ysmvr.command.bone_not_found") + name));
            return 0;
        }
        var store = bridge.store(player);
        if (store != null) {
            store.setPosition(pooled, x, y, z);
        }
        source.sendSuccess(() -> Component.literal(
                tr("ysmvr.command.bone") + name + tr("ysmvr.command.position") + x + ", " + y + ", " + z + tr("ysmvr.command.model_units")), false);
        return 1;
    }

    private static int setBoneScale(CommandSourceStack source, String name, float x, float y, float z) {
        var player = localPlayer(source);
        if (player == null) {
            return 0;
        }
        var bridge = ActiveBridge.get();
        if (bridge == null) {
            return 0;
        }
        int pooled = bridge.resolveBone(player, name);
        if (pooled < 0) {
            source.sendFailure(Component.literal(tr("ysmvr.command.bone_not_found") + name));
            return 0;
        }
        var store = bridge.store(player);
        if (store != null) {
            store.setScale(pooled, x, y, z);
        }
        source.sendSuccess(() -> Component.literal(
                tr("ysmvr.command.bone") + name + tr("ysmvr.command.scale") + x + ", " + y + ", " + z + ")"), false);
        return 1;
    }

    private static int verifyCountdownTicks = -1;

    static LiteralArgumentBuilder<CommandSourceStack> verificationCommand() {
        var duration = RequiredArgumentBuilder.<CommandSourceStack, Integer>argument("seconds", IntegerArgumentType.integer(1, 300))
                .executes(ctx -> startSquatTrace(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "seconds")));
        var squat = LiteralArgumentBuilder.<CommandSourceStack>literal("squat")
                .executes(ctx -> startSquatTrace(ctx.getSource(), 10))
                .then(duration)
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("stop").executes(ctx -> stopSquatTrace(ctx.getSource())));
        var delay = RequiredArgumentBuilder.<CommandSourceStack, Integer>argument("seconds", IntegerArgumentType.integer(0, 30))
                .executes(ctx -> scheduleVerify(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "seconds")));
        return LiteralArgumentBuilder.<CommandSourceStack>literal("verify")
                .executes(ctx -> verifySkeleton(ctx.getSource())).then(squat).then(delay);
    }

    private static int stopSquatTrace(CommandSourceStack source) {
        int samples = StandingVerification.stopSquatTrace();
        if (samples < 0) {
            source.sendFailure(Component.literal(tr("ysmvr.command.no_squat_capture_running")));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(tr("ysmvr.command.squat_capture_stopped_samples") + samples + tr("ysmvr.verify.count_suffix")), false);
        return 1;
    }

    private static int startSquatTrace(CommandSourceStack source, int seconds) {
        if (!StandingVerification.startSquatTrace(localPlayer(source), seconds)) {
            source.sendFailure(Component.literal(tr("ysmvr.command.select_mode_5_and_complete_full_body")));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(tr("ysmvr.command.recording_for") + seconds + tr("ysmvr.command.s_stand_still_squat_slowly_and_rise")), false);
        return 1;
    }

    private static int scheduleVerify(CommandSourceStack source, int seconds) {
        verifyCountdownTicks = Math.max(1, seconds * 20);
        source.sendSuccess(() -> Component.literal(tr("ysmvr.command.checking_in") + seconds + tr("ysmvr.command.s_hold_your_pose")), false);
        return 1;
    }

    public static void tickVerify() {
        DetachedHands.tickVerification();
        StandingVerification.tick();
        if (verifyCountdownTicks < 0) {
            return;
        }
        if (--verifyCountdownTicks > 0) {
            return;
        }
        verifyCountdownTicks = -1;
        int count = captureVerify();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.literal(count >= 0
                    ? tr("ysmvr.command.checked") + count + tr("ysmvr.command.parts_see_ysmvr_verify_in_the_log")
                    : tr("ysmvr.command.check_failed_vr_pose_or_bridge_missing")), false);
        }
    }

    private static int verifySkeleton(CommandSourceStack source) {
        int count = captureVerify();
        if (count < 0) {
            source.sendFailure(Component.literal(tr("ysmvr.command.check_failed_vr_pose_or_bridge_missing")));
            return 0;
        }
        final int captured = count;
        source.sendSuccess(() -> Component.literal(tr("ysmvr.command.checked") + captured
                + tr("ysmvr.command.parts_see_ysmvr_verify_in_the_log")), false);
        return Math.max(1, count);
    }

    private static int captureVerify() {
        LocalPlayer player = Minecraft.getInstance().player;
        Bridge bridge = ActiveBridge.get();
        if (player == null || bridge == null) {
            return -1;
        }
        VRClientAPI api = VRClientAPI.instance();
        VRPose pose = api == null ? null : api.getWorldRenderPose();
        if (pose == null) {
            return -1;
        }
        Vec3 entity = player.getPosition(Minecraft.getInstance().getFrameTime());
        float[] ms = bridge.getModelScale(player);
        float sxz = ms == null ? 1f : ms[0];
        float sy = ms == null ? 1f : ms[1];
        float bodyYaw = (float) Math.toRadians(net.minecraft.util.Mth.rotLerp(
                Minecraft.getInstance().getFrameTime(), player.yBodyRotO, player.yBodyRot));
        var bodyFrame = VrBodyFrame.get(); // One snapshot for the entire sample.
        if (DetachedHands.supportsMode(VrBodyConfig.trackingMode) && bridge == ModernYsmBridge.INSTANCE) {
            boolean handsOnly = ModelProfileStore.get(player, bridge).headsetHandsOnly;
            YsmVrMod.LOGGER.info("[ysmvr][verify] headsetHandsOnly={} model={} trackingEnabled={}",
                    handsOnly, ModelProfileStore.currentKey(player, bridge), ClientSetup.isTrackingEnabled());
            if (handsOnly) DetachedHands.requestVerification();
        }
        if (bodyFrame == null && VrBodyConfig.trackingMode == 5 && FullBodyCalibration.valid()) {
            StandingVerification.request(player);
        }
        YsmVrMod.LOGGER.info("[ysmvr][verify] state trackingMode={} fullBodyCalValid={} bindings={}",
                VrBodyConfig.trackingMode, FullBodyCalibration.valid(), VrBindings.mode());
        YsmVrMod.LOGGER.info("[ysmvr][verify] fbtMode={}", pose.getFBTMode());
        if (bodyFrame != null) {
            LyingEyeView.logVerification(player, bridge, bodyFrame, sxz, sy);
            verifyUpperArm(player, bridge, pose, bodyFrame, sxz, sy, false);
            verifyUpperArm(player, bridge, pose, bodyFrame, sxz, sy, true);
            var headset = pose.getBodyPartData(VRBodyPart.HEAD);
            var bindings = VrBindings.get(VRBodyPart.HEAD);
            var headStore = bridge.store(player);
            if (bindings != null && headStore != null) for (var binding : bindings) {
                var local = headStore.get(bridge.resolveBone(player, binding.boneName));
                YsmVrMod.LOGGER.info("[ysmvr][verify] lyingHead enabled={} bone={} hmdWorld={} localRadians={}",
                        VrBodyConfig.faceTrackingEnabled, binding.boneName, headset == null ? null : headset.getRotation(),
                        local == null ? null : new Vector3f(local.rx(), local.ry(), local.rz()));
            }
        }
        YsmVrMod.LOGGER.info("[ysmvr][verify] frame={} mode={} roll={} yaw={} yoff={} trans={} rotation={}",
                bodyFrame == null ? "legacy-estimate" : "rigid-shared", VrBodyFrame.getMode(),
                VrBodyFrame.isRollFlip(), VrBodyFrame.isYawFlip(), VrBodyFrame.getYOffset(),
                bodyFrame == null ? null : bodyFrame.translation(), bodyFrame == null ? null : bodyFrame.rotation());
        for (VRBodyPart p : VRBodyPart.values()) {
            VRBodyPartData d = pose.getBodyPartData(p);
            YsmVrMod.LOGGER.info("[ysmvr][verify] bodyPart={} data={} pos={}",
                    p, d != null, d == null ? null : d.getPos());
        }
        VRBodyPart[] parts = {
                VRBodyPart.HEAD, VRBodyPart.WAIST,
                VRBodyPart.MAIN_HAND, VRBodyPart.OFF_HAND,
                VRBodyPart.RIGHT_ELBOW, VRBodyPart.LEFT_ELBOW,
                VRBodyPart.RIGHT_KNEE, VRBodyPart.LEFT_KNEE,
                VRBodyPart.RIGHT_FOOT, VRBodyPart.LEFT_FOOT
        };
        int ok = 0;
        for (VRBodyPart part : parts) {
            VRBodyPartData data = pose.getBodyPartData(part);
            if (data == null || data.getPos() == null) continue;
            boolean hand = part == VRBodyPart.MAIN_HAND || part == VRBodyPart.OFF_HAND;
            boolean lyingArm = bodyFrame != null && (hand || part == VRBodyPart.RIGHT_ELBOW || part == VRBodyPart.LEFT_ELBOW);
            VRBodyPart modelPart = part;
            if (lyingArm && hand && pose.isLeftHanded()) {
                modelPart = part == VRBodyPart.MAIN_HAND ? VRBodyPart.OFF_HAND : VRBodyPart.MAIN_HAND;
            }
            String bone = verifyBoneFor(player, bridge, modelPart);
            boolean knee = part == VRBodyPart.LEFT_KNEE || part == VRBodyPart.RIGHT_KNEE;
            boolean lyingLeg = bodyFrame != null && (knee || part == VRBodyPart.LEFT_FOOT || part == VRBodyPart.RIGHT_FOOT);
            if (lyingLeg) {
                var leg = VivecraftPoseTracker.lyingLegChain(player, bridge, part == VRBodyPart.LEFT_KNEE || part == VRBodyPart.LEFT_FOOT);
                if (leg != null) bone = knee ? leg.shin() : leg.foot();
            }
            float[] bp = bridge.getBoneModelPosition(player, bone, lyingArm || lyingLeg);
            if (lyingArm && hand && data.getRotation() != null) {
                float[] p = bridge.getBoneParentRotation(player, bone, true);
                float[] local = bridge.getBoneLocalRotation(player, bone);
                var store = bridge.store(player);
                int id = bridge.resolveBone(player, bone);
                if (store != null && store.isRotationOnly(id)) {
                    var override = store.get(id);
                    if (override != null) local = new float[]{override.rx(), override.ry(), override.rz()};
                }
                if (p != null && local != null) {
                    var grip = bodyFrame.rotation().mul(new org.joml.Quaternionf(p[0], p[1], p[2], p[3]))
                            .rotateZYX(local[2], local[1], local[0]).rotateX((float) (-Math.PI / 2)).normalize();
                    var control = new org.joml.Quaternionf(data.getRotation()).normalize();
                    double degrees = Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(grip.dot(control)))));
                    YsmVrMod.LOGGER.info("[ysmvr][verify] grip part={} anchor={} controller={} modelGrip={} errorDeg={}",
                            part, bone, control, grip, degrees);
                }
            }
            if (bp == null) {
                YsmVrMod.LOGGER.info("[ysmvr][verify] part={} bone={} missing", part, bone);
                continue;
            }
            Vec3 boneWorld = verifyModelToWorld(entity, bp, bodyYaw, sxz, sy, bodyFrame);
            Vec3 tracker = data.getPos();
            Vec3 delta = tracker.subtract(boneWorld);
            YsmVrMod.LOGGER.info("[ysmvr][verify] part={} bone={} tracker={} boneWorld={} delta={} err={}",
                    part, bone, tracker, boneWorld, delta, delta.length());
            ok++;
        }
        var store = bridge.store(player);
        var roots = bridge.rootBoneNames(player);
        if (roots != null) {
            for (String root : roots) {
                int id = bridge.resolveBone(player, root);
                float[] rp = bridge.getBoneModelPosition(player, root);
                if (id < 0 || rp == null) continue;
                Vec3 rw = verifyModelToWorld(entity, rp, bodyYaw, sxz, sy, bodyFrame);
                var rootPose = store == null ? null : store.get(id);
                YsmVrMod.LOGGER.info("[ysmvr][verify] rootBone={} id={} parent={} world={} pose={} rotPosOnly={} entity={} bodyYaw={} scale=({},{})",
                        root, id, bridge.getParentBoneName(player, root), rw, rootPose,
                        store != null && store.isRotationPositionOnly(id),
                        entity, bodyYaw, sxz, sy);
            }
        }        return ok;
    }
    private static void verifyUpperArm(LocalPlayer player, Bridge bridge, VRPose pose, VrBodyFrame.Snapshot frame,
                                       float sxz, float sy, boolean left) {
        var part = left ? VRBodyPart.LEFT_ELBOW : VRBodyPart.RIGHT_ELBOW;
        var data = pose.getBodyPartData(part);
        var rotation = data == null ? null : data.getRotation();
        var measured = FullBodyCalibration.upperArmDirection(player, ModelProfileStore.currentKey(player, bridge), left, rotation);
        var chain = VivecraftPoseTracker.armChain(player, bridge, left ? VRBodyPart.OFF_HAND : VRBodyPart.MAIN_HAND);
        Vector3f solved = null;
        if (chain != null) {
            float[] shoulder = bridge.getBoneModelPosition(player, chain.upper(), true);
            float[] elbow = bridge.getBoneModelPosition(player, chain.fore(), true);
            if (shoulder != null && elbow != null) {
                var segment = VrBodyFrame.scaledPivot(elbow, sxz, sy).sub(VrBodyFrame.scaledPivot(shoulder, sxz, sy));
                if (segment.lengthSquared() > 1e-8f) solved = frame.rotation().transform(segment.normalize());
            }
        }
        YsmVrMod.LOGGER.info("[ysmvr][verify] upperArm part={} sensorRotation={} measuredWorldDir={} solvedWorldDir={}",
                part, rotation, measured, solved);
    }

    private static int setLyingEyes(CommandSourceStack source, boolean enabled) {
        VrViewConfig.lyingEyesEnabled = enabled;
        if (!enabled) LyingEyeView.clear();
        VrViewConfig.save();
        source.sendSuccess(() -> Component.literal(tr("ysmvr.command.lying_eye_tracking") + (enabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))), false);
        return 1;
    }

    private static String verifyBoneFor(LocalPlayer player, Bridge bridge, VRBodyPart part) {
        var list = VrBindings.get(part);
        String base = list != null && !list.isEmpty() && list.get(0).boneName != null
                ? list.get(0).boneName : switch (part) {
            case HEAD -> "Head";
            case WAIST -> "UpBody";
            case MAIN_HAND -> "RightForeArm";
            case OFF_HAND -> "LeftForeArm";
            case RIGHT_ELBOW -> "RightForeArm";
            case LEFT_ELBOW -> "LeftForeArm";
            case RIGHT_KNEE -> "RightLowerLeg";
            case LEFT_KNEE -> "LeftLowerLeg";
            case RIGHT_FOOT -> "RightLowerLeg";
            case LEFT_FOOT -> "LeftLowerLeg";
            default -> "Head";
        };
        return switch (part) {
            case MAIN_HAND, OFF_HAND -> {
                String anchor = bridge.getItemAnchorBone(player, base);
                yield anchor != null ? anchor : findVerifyChild(bridge, player, base, "hand", "locator");
            }
            case RIGHT_FOOT -> findVerifyChild(bridge, player, base, "foot", "toe", "ankle");
            case LEFT_FOOT -> findVerifyChild(bridge, player, base, "foot", "toe", "ankle");
            case RIGHT_ELBOW -> "RightForeArm";
            case LEFT_ELBOW -> "LeftForeArm";
            case RIGHT_KNEE -> "RightLowerLeg";
            case LEFT_KNEE -> "LeftLowerLeg";
            default -> base;
        };
    }

    private static String findVerifyChild(Bridge bridge, LocalPlayer player, String parent, String... keywords) {
        var bones = bridge.listBones(player);
        if (bones == null || parent == null) return parent;
        for (String name : bones) {
            if (name == null) continue;
            if (!parent.equals(bridge.getParentBoneName(player, name))) continue;
            String n = name.toLowerCase(java.util.Locale.ROOT);
            for (String k : keywords) {
                if (n.contains(k)) return name;
            }
        }
        return parent;
    }
    private static Vec3 verifyModelToWorld(Vec3 entity, float[] bonePos, float bodyYaw,
                                            float scaleXZ, float scaleY, VrBodyFrame.Snapshot bodyFrame) {
        Vector3f p = VrBodyFrame.scaledPivot(bonePos, scaleXZ, scaleY);
        if (bodyFrame != null) {
            p = bodyFrame.toEntity(p);
            return entity.add(p.x, p.y, p.z);
        }
        double theta = Math.PI - bodyYaw;
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        double mx = p.x;
        double my = p.y;
        double mz = p.z;
        return new Vec3(entity.x + mx * cos + mz * sin,
                entity.y + my,
                entity.z - mx * sin + mz * cos);
    }
    private static int listBones(CommandSourceStack source) {
        var player = localPlayer(source);
        if (player == null) {
            return 0;
        }
        var bridge = ActiveBridge.get();
        if (bridge == null) {
            return 0;
        }
        var names = bridge.listBones(player);
        if (names.isEmpty()) {
            source.sendFailure(Component.literal(tr("ysmvr.command.no_ysm_model_loaded")));
            return 0;
        }
        var store = bridge.store(player);
        List<String> lines = new ArrayList<>();
        lines.add(tr("ysmvr.command.bones") + names.size());
        for (var name : names) {
            int pooled = bridge.resolveBone(player, name);
            var pose = store == null ? null : store.get(pooled);
            lines.add(pose == null ? "  " + name : "  " + name + tr("ysmvr.command.overridden"));
        }
        source.sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
        return 1;
    }

    private static int status(CommandSourceStack source) {
        var player = localPlayer(source);
        if (player == null) {
            return 0;
        }
        var bridge = ActiveBridge.get();
        List<String> lines = new ArrayList<>();
        if (bridge == null) {
            lines.add(tr("ysmvr.command.ysm_bridge_unavailable_843"));
        } else {
            lines.add(tr("ysmvr.command.ysm_bridge") + (bridge instanceof ModernYsmBridge ? "ModernYSM" : tr("ysmvr.command.official_3_0")));
            lines.add(tr("ysmvr.command.model_loaded") + bridge.isModelLoaded(player));
            lines.add(tr("ysmvr.command.controller_attached") + bridge.isAttached(player));
            var store = bridge.store(player);
            lines.add(tr("ysmvr.command.overrides") + (store == null ? 0 : store.overrides().size()));
        }
        lines.add(tr("ysmvr.command.tracking_active") + ClientSetup.isTrackingEnabled());
        lines.add(tr("ysmvr.command.view_binding") + (VrViewConfig.enabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.head_bone_850") + VrViewConfig.resolvedHeadBone() + "）");
        String scaleBone = bridge == null ? null : bridge.modelScaleBone(player);
        float actualModelScale = VrBodyConfig.modelScale;
        lines.add(tr("ysmvr.command.height_match") + (VrBodyConfig.scaleEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.player_size") + String.format("%.3fx", ModelProfileStore.effectivePlayerSize(player, bridge))
                + tr("ysmvr.command.player_only_851")
                + tr("ysmvr.command.model_size") + String.format("%.2fx", VrBodyConfig.modelScale)
                + tr("ysmvr.command.model_offset") + String.format(java.util.Locale.ROOT,
                        "(%.1f,%.1f,%.1f)", VrBodyConfig.modelOffsetX,
                        VrBodyConfig.modelOffsetY, VrBodyConfig.modelOffsetZ)
                + tr("ysmvr.command.actual_model_scale") + String.format("%.2fx", actualModelScale)
                + tr("ysmvr.command.grip_ratio") + String.format("%.2fx", VivecraftPoseTracker.latestHandScaleRatio)
                + (Math.abs(actualModelScale - 1.0f) > 1.0e-3f
                        ? (scaleBone == null ? tr("ysmvr.command.unsupported") : tr("ysmvr.command.scale_bone") + scaleBone + "）") : "")
                + tr("ysmvr.command.hide_head_858") + (VrBodyConfig.hideHeadEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.hide_on_sneak_move_859") + (VrBodyConfig.hideModelSneakMoving ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.torso_on_move_860") + (VrBodyConfig.pauseUpperBodyOnMove ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.torso_with_item_861") + (VrBodyConfig.pauseUpperBodyOnHold ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.lower_y_with_item_862") + (VrBodyConfig.pauseLowerBodyOnHold ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.pause_tacz_hands_863") + (VrBodyConfig.pauseTaczHandAnimations ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.hide_ysm_hands_in_vr_864") + (VrBodyConfig.hideYsmFirstPersonArms ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.hotbar_on_top_865") + (VrBodyConfig.hotbarOverModel ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off")));
        lines.add(tr("ysmvr.command.copy_vanilla_pose") + (VrBodyConfig.vanillaCopyEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.freeze_animations_866") + (VrBodyConfig.freezeModelAnimations ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.move_animation_867") + (VrBodyConfig.moveAnimationEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.attack_animation_868") + (VrBodyConfig.attackAnimationEnabled ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off")));
        lines.add(tr("ysmvr.command.track_hands_869") + (VrBodyConfig.handPositionTracking ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.align_held_items_870") + (VrBodyConfig.handItemAlign ? tr("ysmvr.sim.enabled") : tr("ysmvr.main.off"))
                + tr("ysmvr.command.status") + alignmentStatus(VivecraftPoseTracker.latestHandAlignState) + "）");
        lines.add(tr("ysmvr.command.model_fit") + ModelProfileStore.currentKey(player, bridge)
                + "（/ysmvr profile gui）");
        lines.add(tr("ysmvr.command.head_yaw_offset") + VrBodyConfig.headYawOffset + "°");
        if (ModList.get().isLoaded("vivecraft")) {
            try {
                var api = org.vivecraft.api.client.VRClientAPI.instance();
                lines.add(tr("ysmvr.command.vivecraft_vr_active") + (api != null && api.isVRActive())
                        + tr("ysmvr.command.fbt_mode") + (api != null ? api.getFBTMode() : "?"));
                // 逐部位数据可用性：=无 的部位 Vivecraft 没有提供追踪数据
                // （膝/肘部位要求扩展 FBT 校准完成，见 /ysmvr bind GUI 底部 FBT 模式）
                if (api != null && api.isVRActive()) {
                    var pose = api.getWorldRenderPose();
                    if (pose != null) {
                        var sb = new StringBuilder(tr("ysmvr.command.fbt_data"));
                        for (var part : org.vivecraft.api.data.VRBodyPart.values()) {
                            if (part == org.vivecraft.api.data.VRBodyPart.HEAD) {
                                continue;
                            }
                            sb.append(partLabel(part)).append("=")
                                    .append(pose.getBodyPartData(part) != null ? tr("ysmvr.command.yes") : tr("ysmvr.command.no"));
                        }
                        lines.add(sb.toString().trim());
                        // 自识别：未分配角色的原始追踪器按位置分类补足的部位
                        float bodyYaw = (float) Math.toRadians(net.minecraft.util.Mth.rotLerp(
                                Minecraft.getInstance().getFrameTime(),
                                player.yBodyRotO, player.yBodyRot));
                        var self = VrRawTrackers.classify(pose, bodyYaw);
                        if (!self.isEmpty()) {
                            var selfSb = new StringBuilder(tr("ysmvr.command.detected"));
                            for (var part : self.keySet()) {
                                selfSb.append(partLabel(part)).append(" ");
                            }
                            lines.add(selfSb.toString().trim());
                        }
                    }
                }
            } catch (Throwable t) {
                lines.add(tr("ysmvr.command.vivecraft_status_error") + t.getClass().getSimpleName() + ")");
            }
        } else {
            lines.add(tr("ysmvr.command.vivecraft_not_installed"));
        }
        source.sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
        return 1;
    }

    /** VR 部位的显示名（与绑定 GUI 的部位命名一致）。 */
    private static String alignmentStatus(String diagnostic) {
        if(diagnostic==null)return tr("ysmvr.status.idle");
        int separator=diagnostic.indexOf('（');
        String state=separator<0?diagnostic:diagnostic.substring(0,separator);
        String label=switch(state) {
            case "未运行" -> tr("ysmvr.status.idle");
            case "已对齐" -> tr("ysmvr.status.aligned");
            case "跳过" -> tr("ysmvr.status.skip");
            case "无需修正" -> tr("ysmvr.status.ok");
            case "关闭" -> tr("ysmvr.main.off");
            default -> state;
        };
        return separator<0?label:label+diagnostic.substring(separator).replace(" 且 "," & ");
    }

    private static String partLabel(org.vivecraft.api.data.VRBodyPart part) {
        return switch (part) {
            case HEAD -> tr("ysmvr.command.head");
            case MAIN_HAND -> tr("ysmvr.bind.main_hand");
            case OFF_HAND -> tr("ysmvr.bind.off_hand");
            case WAIST -> tr("ysmvr.command.waist");
            case RIGHT_FOOT -> tr("ysmvr.bind.r_shin");
            case LEFT_FOOT -> tr("ysmvr.bind.l_shin");
            case RIGHT_KNEE -> tr("ysmvr.bind.r_thigh");
            case LEFT_KNEE -> tr("ysmvr.bind.l_thigh");
            case RIGHT_ELBOW -> tr("ysmvr.bind.r_upper_arm");
            case LEFT_ELBOW -> tr("ysmvr.bind.l_upper_arm");
        };
    }

    /**
     * 从指令源取本地玩家。
     * <p>
     * 注意：单机下指令在集成服务器端执行，source.getEntity() 是 ServerPlayer
     * 而非 LocalPlayer（客户端与服务端是不同对象，走本地网络栈）——因此与 YSM 官方
     * CommandUtil 一样用 UUID 比对，且始终返回客户端的 Minecraft.player。
     */
    private static LocalPlayer localPlayer(CommandSourceStack source) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            source.sendFailure(Component.literal(tr("ysmvr.command.no_local_player")));
            return null;
        }
        var sender = source.getEntity();
        if (sender != null && !sender.getUUID().equals(player.getUUID())) {
            source.sendFailure(Component.literal(tr("ysmvr.command.local_player_only")));
            return null;
        }
        return player;
    }
}
