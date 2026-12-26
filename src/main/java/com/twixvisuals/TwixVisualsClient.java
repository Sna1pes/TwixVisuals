package com.twixvisuals;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public class TwixVisualsClient implements ClientModInitializer {

    private static LivingEntity currentTarget = null;
    private static int targetHoldTicks = 0;
    private static float animProgress = 0.0f;

    // Оптимизировано под Mali-G68: 36 сегментов дают идеально гладкий круг при минимуме вершин
    private static final int SEGMENTS = 36;

    @Override
    public void onInitializeClient() {
        // Отслеживание цели без нагрузки на тики
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null) {
                currentTarget = null;
                targetHoldTicks = 0;
                return;
            }

            // Если прицел наведен на живую сущность — захватываем цель на 2.5 секунды (50 тиков)
            if (client.crosshairTarget instanceof EntityHitResult hitResult) {
                Entity hit = hitResult.getEntity();
                if (hit instanceof LivingEntity living && living.isAlive() && living != client.player) {
                    currentTarget = living;
                    targetHoldTicks = 50;
                }
            }

            if (targetHoldTicks > 0) {
                targetHoldTicks--;
                if (currentTarget == null || !currentTarget.isAlive() || currentTarget.distanceTo(client.player) > 12.0f) {
                    currentTarget = null;
                    targetHoldTicks = 0;
                }
            } else {
                currentTarget = null;
            }
        });

        // Отрисовка Orbital TargetESP поверх мира (совместимо с Sodium и MobileGlues)
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.world == null) return;

            // Плавная анимация появления и исчезновения (60+ FPS)
            float delta = context.tickCounter().getTickDelta(true);
            float targetAlpha = (currentTarget != null) ? 1.0f : 0.0f;
            animProgress = MathHelper.lerp(0.12f, animProgress, targetAlpha);

            if (animProgress < 0.02f || currentTarget == null) return;

            MatrixStack matrices = context.matrixStack();
            VertexConsumerProvider consumers = context.consumers();
            if (matrices == null || consumers == null) return;

            Vec3d camPos = context.camera().getPos();

            // Плавная интерполяция координат цели между тиками
            double tx = MathHelper.lerp(delta, currentTarget.lastRenderX, currentTarget.getX()) - camPos.x;
            double ty = MathHelper.lerp(delta, currentTarget.lastRenderY, currentTarget.getY()) - camPos.y;
            double tz = MathHelper.lerp(delta, currentTarget.lastRenderZ, currentTarget.getZ()) - camPos.z;

            float height = currentTarget.getHeight();
            float radius = Math.max(0.65f, currentTarget.getWidth() * 0.95f);
            float time = (System.currentTimeMillis() % 100000L) / 1000.0f;

            matrices.push();
            matrices.translate(tx, ty + height * 0.52f, tz);

            VertexConsumer buffer = consumers.getBuffer(RenderLayer.getDebugQuads());

            // 1-е орбитальное кольцо (наклон +24 градуса, вращение по часовой)
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(24.0f));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(time * 135.0f));
            drawOrbitalRibbon(matrices.peek().getPositionMatrix(), buffer, radius * animProgress, 0.075f, time, animProgress, false);
            matrices.pop();

            // 2-е орбитальное кольцо (наклон -24 градуса, вращение против часовой)
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-24.0f));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-time * 110.0f));
            drawOrbitalRibbon(matrices.peek().getPositionMatrix(), buffer, (radius + 0.08f) * animProgress, 0.06f, time + 1.5f, animProgress * 0.85f, true);
            matrices.pop();

            matrices.pop();
        });
    }

    private static void drawOrbitalRibbon(Matrix4f matrix, VertexConsumer buffer, float radius, float bandHeight, float time, float alphaScale, boolean reverseColors) {
        float halfH = bandHeight * 0.5f;

        for (int i = 0; i < SEGMENTS; i++) {
            float progress1 = (float) i / SEGMENTS;
            float progress2 = (float) (i + 1) / SEGMENTS;

            float angle1 = progress1 * MathHelper.TAU;
            float angle2 = progress2 * MathHelper.TAU;

            float x1 = MathHelper.cos(angle1) * radius;
            float z1 = MathHelper.sin(angle1) * radius;
            float x2 = MathHelper.cos(angle2) * radius;
            float z2 = MathHelper.sin(angle2) * radius;

            // Динамический неоновый градиент (Бирюзовый <-> Фиолетовый) с бегущей волной яркости
            float wave1 = 0.5f + 0.5f * MathHelper.sin(angle1 * 2.0f - time * 4.5f);
            float wave2 = 0.5f + 0.5f * MathHelper.sin(angle2 * 2.0f - time * 4.5f);

            int c1 = getGradientColor(wave1, alphaScale, reverseColors);
            int c2 = getGradientColor(wave2, alphaScale, reverseColors);

            // Внешняя грань ленты
            buffer.vertex(matrix, x1, -halfH, z1).color(c1);
            buffer.vertex(matrix, x1, halfH, z1).color(c1);
            buffer.vertex(matrix, x2, halfH, z2).color(c2);
            buffer.vertex(matrix, x2, -halfH, z2).color(c2);

            // Внутренняя грань ленты (чтобы кольцо было видно со всех ракурсов)
            buffer.vertex(matrix, x2, -halfH, z2).color(c2);
            buffer.vertex(matrix, x2, halfH, z2).color(c2);
            buffer.vertex(matrix, x1, halfH, z1).color(c1);
            buffer.vertex(matrix, x1, -halfH, z1).color(c1);
        }
    }

    private static int getGradientColor(float factor, float alphaScale, boolean reverse) {
        if (reverse) factor = 1.0f - factor;

        // Цвет А: Неоновый бирюзовый (0, 245, 212) | Цвет Б: Электрик фиолетовый (155, 93, 229)
        int r = (int) MathHelper.lerp(factor, 0, 155);
        int g = (int) MathHelper.lerp(factor, 245, 93);
        int b = (int) MathHelper.lerp(factor, 212, 229);
        int a = (int) ((110 + factor * 125) * alphaScale);

        return (MathHelper.clamp(a, 0, 255) << 24)
             | (MathHelper.clamp(r, 0, 255) << 16)
             | (MathHelper.clamp(g, 0, 255) << 8)
             | MathHelper.clamp(b, 0, 255);
    }
}

