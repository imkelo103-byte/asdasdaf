package com.example.oreesp;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class OreEspClient implements ClientModInitializer {

    /** Seed of the world this mod was set up for (used only for the join check). */
    private static final long WORLD_SEED = -497283650123456789L;

    /** Scan radius in blocks around the player, and ticks between scans. */
    private static final int RADIUS = 24;
    private static final int SCAN_INTERVAL = 20;

    private static boolean enabled = true;
    private static KeyBinding toggleKey;
    private static int timer = 0;

    private static final List<BlockPos> coal = new ArrayList<>();
    private static final List<BlockPos> emerald = new ArrayList<>();

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.oreesp.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.oreesp"));

        ClientTickEvents.END_CLIENT_TICK.register(OreEspClient::onTick);
        WorldRenderEvents.LAST.register(ctx -> render(ctx.matrixStack(), ctx.camera().getPos()));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (client.getServer() == null || client.player == null) return;
            long seed = client.getServer().getOverworld().getSeed();
            boolean match = seed == WORLD_SEED;
            client.player.sendMessage(Text.literal(
                    "Ore ESP: " + (match ? "seed matches your configured world." : "this world's seed is " + seed + " (not your configured seed).")), false);
        });
    }

    private static void onTick(MinecraftClient mc) {
        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            if (mc.player != null) {
                mc.player.sendMessage(Text.literal("Ore ESP: " + (enabled ? "ON" : "OFF")), true);
            }
        }
        if (!enabled || mc.world == null || mc.player == null) {
            coal.clear();
            emerald.clear();
            return;
        }
        if (++timer % SCAN_INTERVAL != 0) return;
        scan(mc.world, mc.player.getBlockPos());
    }

    private static void scan(ClientWorld world, BlockPos center) {
        coal.clear();
        emerald.clear();
        int minY = Math.max(world.getBottomY(), center.getY() - RADIUS);
        int maxY = Math.min(world.getTopY() - 1, center.getY() + RADIUS);
        BlockPos.Mutable p = new BlockPos.Mutable();
        for (int x = center.getX() - RADIUS; x <= center.getX() + RADIUS; x++) {
            for (int z = center.getZ() - RADIUS; z <= center.getZ() + RADIUS; z++) {
                for (int y = minY; y <= maxY; y++) {
                    p.set(x, y, z);
                    BlockState state = world.getBlockState(p);
                    Block b = state.getBlock();
                    if (b == Blocks.DEEPSLATE_COAL_ORE) {
                        coal.add(p.toImmutable());
                    } else if (b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE) {
                        emerald.add(p.toImmutable());
                    }
                }
            }
        }
    }

    private static void render(net.minecraft.client.util.math.MatrixStack matrices, Vec3d cam) {
        if (!enabled || matrices == null || (coal.isEmpty() && emerald.isEmpty())) return;

        Matrix4f m = matrices.peek().getPositionMatrix();

        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (BlockPos pos : coal) box(buf, m, pos, cam, 0.85f, 0.85f, 0.85f, 0.5f);
        for (BlockPos pos : emerald) box(buf, m, pos, cam, 0.1f, 1.0f, 0.3f, 0.55f);
        BufferRenderer.drawWithGlobalProgram(buf.end());

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void box(BufferBuilder b, Matrix4f m, BlockPos pos, Vec3d cam,
                            float r, float g, float bl, float a) {
        float x0 = (float) (pos.getX() - cam.x), x1 = x0 + 1;
        float y0 = (float) (pos.getY() - cam.y), y1 = y0 + 1;
        float z0 = (float) (pos.getZ() - cam.z), z1 = z0 + 1;

        // bottom, top
        quad(b, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, bl, a);
        quad(b, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, bl, a);
        // north, south
        quad(b, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, bl, a);
        quad(b, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, bl, a);
        // west, east
        quad(b, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, bl, a);
        quad(b, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, bl, a);
    }

    private static void quad(BufferBuilder b, Matrix4f m,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float r, float g, float bl, float a) {
        b.vertex(m, ax, ay, az).color(r, g, bl, a);
        b.vertex(m, bx, by, bz).color(r, g, bl, a);
        b.vertex(m, cx, cy, cz).color(r, g, bl, a);
        b.vertex(m, dx, dy, dz).color(r, g, bl, a);
    }
}
