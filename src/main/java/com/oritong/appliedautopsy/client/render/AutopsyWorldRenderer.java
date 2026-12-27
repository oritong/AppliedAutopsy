package com.oritong.appliedautopsy.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.oritong.appliedautopsy.api.AutopsyCause;
import com.oritong.appliedautopsy.api.AutopsyIconSpec;
import com.oritong.appliedautopsy.api.AutopsyLangKeys;
import com.oritong.appliedautopsy.api.AutopsySeverity;
import com.oritong.appliedautopsy.api.ProviderTargetFinding;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;

/**
 * Wall-hack 3D diagnostic overlay and 3-tier distance LOD floating label renderer.
 *
 * <p>Renders at {@link RenderLevelStageEvent.Stage#AFTER_LEVEL} after terrain,
 * translucency, particles, and weather have composited to the main render target,
 * with strict {@link RenderSystem} state restoration in {@code finally}.
 */
public final class AutopsyWorldRenderer {
    private static final double CLOSE_DISTANCE = 8.0;
    private static final double FAR_DISTANCE = 32.0;
    private static final double CLUSTER_RADIUS_SQR = 3.0 * 3.0;
    private static final float CLOSE_TARGET_OPACITY_MULT = 0.30F;

    private static final float PROVIDER_LINE_WIDTH = 2.0F;
    private static final float TARGET_LINE_WIDTH = 2.8F;
    private static final float ARROW_LINE_WIDTH = 2.2F;
    private static final double BOX_OUTSET = 0.004;
    private static final double SAME_POS_TARGET_OUTSET = 0.022;
    private static final double LABEL_Y_OFFSET = 1.28;

    private static final int ICON_SIZE = 16;
    private static final int PILL_ACCENT_W = 2;
    private static final int PILL_PAD_X = 4;
    private static final int PILL_PAD_Y = 3;
    private static final int PILL_ICON_GAP = 4;
    private static final int PILL_LINE_GAP = 2;

    private static final int PILL_BG_ARGB = 0xCC181A20;
    private static final int PILL_BORDER_ARGB = 0xA0383D4A;
    private static final int TEXT_PRIMARY_ARGB = 0xFFF4F6FA;
    private static final int TEXT_DETAIL_ARGB = 0xFFC8CCD4;

    private AutopsyWorldRenderer() {
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }

        ResourceLocation currentDim = level.dimension().location();
        List<WaypointManager.ActiveWaypoint> waypoints = WaypointManager.getInstance().snapshotForDimension(currentDim);
        if (waypoints.isEmpty()) {
            return;
        }

        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        long gameTicks = level.getGameTime();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double animTimeSec = (gameTicks + partialTick) / 20.0;

        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();

        try {
            applyWallHackState();
            renderBoxesAndArrows(poseStack, cameraPos, waypoints, animTimeSec);
            renderFloatingLabels(mc, poseStack, camera, waypoints, gameTicks);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.lineWidth(1.0F);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void applyWallHackState() {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void renderBoxesAndArrows(
        PoseStack poseStack,
        Vec3 cameraPos,
        List<WaypointManager.ActiveWaypoint> waypoints,
        double animTimeSec
    ) {
        Tesselator tesselator = Tesselator.getInstance();
        double pulse = 0.5 + 0.5 * Math.sin(animTimeSec * Math.PI * 2.0 / 1.8);
        float breathAlphaBase = (float) (0.65 + 0.35 * pulse);
        float breathLuminance = (float) (0.86 + 0.14 * pulse);

        float provR = red(AutopsySeverity.PROVIDER_OUTLINE_RGB);
        float provG = green(AutopsySeverity.PROVIDER_OUTLINE_RGB);
        float provB = blue(AutopsySeverity.PROVIDER_OUTLINE_RGB);

        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();

        try {
            // 1) Provider thin Fluix Purple outlines (+ subtle facing indicator when providerFace != null)
            RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
            RenderSystem.lineWidth(PROVIDER_LINE_WIDTH);
            BufferBuilder providerBuf = tesselator.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
            for (WaypointManager.ActiveWaypoint wp : waypoints) {
                ProviderTargetFinding finding = wp.finding();
                BlockPos providerPos = finding.providerPos();
                double provDist = cameraPos.distanceTo(Vec3.atCenterOf(providerPos));
                float provAlpha = provDist < CLOSE_DISTANCE ? 0.55F : 0.85F;

                emitBlockWireBox(
                    pose,
                    providerBuf,
                    providerPos,
                    cameraPos,
                    BOX_OUTSET,
                    provR,
                    provG,
                    provB,
                    provAlpha
                );
                if (finding.providerFace() != null) {
                    emitFaceIndicatorSquare(
                        pose,
                        providerBuf,
                        providerPos,
                        cameraPos,
                        finding.providerFace(),
                        BOX_OUTSET + 0.002,
                        provR,
                        provG,
                        provB,
                        Math.min(1.0F, provAlpha + 0.10F)
                    );
                }
            }
            drawMeshIfPresent(providerBuf);

            // 2) Target severity breathing outlines (drops to 30% opacity when distance < 8 blocks)
            RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
            RenderSystem.lineWidth(TARGET_LINE_WIDTH);
            BufferBuilder targetBuf = tesselator.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
            for (WaypointManager.ActiveWaypoint wp : waypoints) {
                ProviderTargetFinding finding = wp.finding();
                BlockPos targetPos = resolveTargetBoxPos(finding);
                if (targetPos == null) {
                    continue;
                }

                int sevRgb = finding.severity().rgb();
                float r = clamp01(red(sevRgb) * breathLuminance);
                float g = clamp01(green(sevRgb) * breathLuminance);
                float b = clamp01(blue(sevRgb) * breathLuminance);

                double targetDist = cameraPos.distanceTo(Vec3.atCenterOf(targetPos));
                float alpha = breathAlphaBase;
                if (targetDist < CLOSE_DISTANCE) {
                    alpha *= CLOSE_TARGET_OPACITY_MULT;
                }

                double outset = targetPos.equals(finding.providerPos()) ? SAME_POS_TARGET_OUTSET : BOX_OUTSET;
                emitBlockWireBox(pose, targetBuf, targetPos, cameraPos, outset, r, g, b, alpha);
            }
            drawMeshIfPresent(targetBuf);

            // 3) Minimalist directional flow short-arrows connecting provider center to target center
            RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
            RenderSystem.lineWidth(ARROW_LINE_WIDTH);
            BufferBuilder arrowBuf = tesselator.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
            for (WaypointManager.ActiveWaypoint wp : waypoints) {
                ProviderTargetFinding finding = wp.finding();
                BlockPos targetPos = finding.targetPos();
                BlockPos providerPos = finding.providerPos();
                if (targetPos == null || targetPos.equals(providerPos)) {
                    continue;
                }

                int sevRgb = finding.severity().rgb();
                float tgtR = clamp01(red(sevRgb) * breathLuminance);
                float tgtG = clamp01(green(sevRgb) * breathLuminance);
                float tgtB = clamp01(blue(sevRgb) * breathLuminance);

                double targetDist = cameraPos.distanceTo(Vec3.atCenterOf(targetPos));
                float alpha = targetDist < CLOSE_DISTANCE ? 0.35F : 0.90F;

                emitFlowShortArrow(
                    pose,
                    arrowBuf,
                    cameraPos,
                    Vec3.atCenterOf(providerPos),
                    Vec3.atCenterOf(targetPos),
                    provR, provG, provB,
                    tgtR, tgtG, tgtB,
                    alpha
                );
            }
            drawMeshIfPresent(arrowBuf);
        } finally {
            poseStack.popPose();
        }
    }

    @Nullable
    private static BlockPos resolveTargetBoxPos(ProviderTargetFinding finding) {
        if (finding.targetPos() != null) {
            return finding.targetPos();
        }
        if (finding.providerFace() != null) {
            return finding.providerPos().relative(finding.providerFace());
        }
        return finding.providerPos();
    }

    private static void renderFloatingLabels(
        Minecraft mc,
        PoseStack poseStack,
        Camera camera,
        List<WaypointManager.ActiveWaypoint> waypoints,
        long gameTicks
    ) {
        Vec3 cameraPos = camera.getPosition();
        List<LabelCluster> clusters = buildLabelClusters(waypoints, cameraPos);
        if (clusters.isEmpty()) {
            return;
        }

        // Painter's order: draw farthest clusters first so nearer labels cleanly occlude farther ones.
        clusters.sort(Comparator.comparingDouble(LabelCluster::distance).reversed());

        Font font = mc.font;
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        Vector3f look = camera.getLookVector();
        Tesselator tesselator = Tesselator.getInstance();

        for (LabelCluster cluster : clusters) {
            Vec3 rel = cluster.anchor().subtract(cameraPos);
            double forwardDot = rel.x * look.x() + rel.y * look.y() + rel.z * look.z();
            if (forwardDot <= 0.05) {
                continue;
            }

            ProviderTargetFinding rep = cluster.representative();
            int distMeters = Math.max(1, (int) Math.round(cluster.distance()));
            Component distComp = Component.translatable(AutopsyLangKeys.HUD_DISTANCE_METERS, distMeters);
            Component clusterSuffix = cluster.count() > 1
                ? Component.translatable(AutopsyLangKeys.HUD_CLUSTER_SUFFIX, cluster.count())
                : null;

            Component line1;
            @Nullable Component line2 = null;

            if (cluster.tier() == LodTier.FAR) {
                MutableComponent farLine = distComp.copy();
                if (clusterSuffix != null) {
                    farLine.append(" ").append(clusterSuffix);
                }
                line1 = farLine;
            } else {
                MutableComponent midLine = buildTranslatable(rep.titleKey(), rep.titleArgs()).copy()
                    .append(" · ")
                    .append(distComp);
                if (clusterSuffix != null) {
                    midLine.append(" ").append(clusterSuffix);
                }
                line1 = midLine;
                if (cluster.tier() == LodTier.CLOSE) {
                    line2 = buildTranslatable(rep.detailKey(), rep.detailArgs());
                }
            }

            int line1W = font.width(line1);
            int line2W = line2 != null ? font.width(line2) : 0;
            int textMaxW = Math.max(line1W, line2W);

            boolean twoLine = line2 != null;
            int textBlockH = twoLine ? (font.lineHeight * 2 + PILL_LINE_GAP) : ICON_SIZE;
            int contentH = Math.max(ICON_SIZE, textBlockH);
            int totalH = PILL_PAD_Y * 2 + contentH;
            int totalW = PILL_ACCENT_W + PILL_PAD_X + ICON_SIZE + PILL_ICON_GAP + textMaxW + PILL_PAD_X + 1;

            float left = -totalW / 2.0F;
            float top = -totalH;
            float iconX = left + PILL_ACCENT_W + PILL_PAD_X;
            float iconY = top + PILL_PAD_Y + (contentH - ICON_SIZE) / 2.0F;
            float textX = iconX + ICON_SIZE + PILL_ICON_GAP;
            float line1Y = twoLine
                ? (top + PILL_PAD_Y + (contentH - textBlockH) / 2.0F)
                : (top + PILL_PAD_Y + (contentH - font.lineHeight) / 2.0F + 0.5F);
            float line2Y = line1Y + font.lineHeight + PILL_LINE_GAP;

            float scale = computeBillboardScale(cluster.distance());

            poseStack.pushPose();
            try {
                poseStack.translate(rel.x, rel.y, rel.z);
                poseStack.mulPose(camera.rotation());
                poseStack.scale(scale, -scale, scale);
                Matrix4f matrix = poseStack.last().pose();

                // Re-apply wall-hack state because Font's endBatch() resets depth/blend state.
                applyWallHackState();

                // 1) Dark technical pill backdrop + subtle 1px border + severity left accent bar
                drawPillBackdrop(tesselator, matrix, left, top, totalW, totalH, rep.severity().rgb());

                // 2) Animated vertical-strip 16x16 icon sampled strictly on a single frame slice
                drawAnimatedIconQuad(tesselator, matrix, rep.icon(), gameTicks, iconX, iconY, ICON_SIZE);

                // 3) See-through wall-hack text, flushed immediately for strict back-to-front ordering
                font.drawInBatch(
                    line1,
                    textX,
                    line1Y,
                    TEXT_PRIMARY_ARGB,
                    false,
                    matrix,
                    bufferSource,
                    Font.DisplayMode.SEE_THROUGH,
                    0,
                    LightTexture.FULL_BRIGHT
                );
                if (line2 != null) {
                    font.drawInBatch(
                        line2,
                        textX,
                        line2Y,
                        TEXT_DETAIL_ARGB,
                        false,
                        matrix,
                        bufferSource,
                        Font.DisplayMode.SEE_THROUGH,
                        0,
                        LightTexture.FULL_BRIGHT
                    );
                }
                bufferSource.endBatch();
            } finally {
                poseStack.popPose();
            }
        }
    }

    private static List<LabelCluster> buildLabelClusters(
        List<WaypointManager.ActiveWaypoint> waypoints,
        Vec3 cameraPos
    ) {
        List<LabelCluster> result = new ArrayList<>();
        List<WaypointManager.ActiveWaypoint> midFar = new ArrayList<>();

        for (WaypointManager.ActiveWaypoint wp : waypoints) {
            Vec3 anchor = labelAnchorOf(wp.finding());
            double dist = cameraPos.distanceTo(anchor);
            if (dist < CLOSE_DISTANCE) {
                result.add(new LabelCluster(wp.finding(), anchor, dist, 1, LodTier.CLOSE));
            } else {
                midFar.add(wp);
            }
        }

        if (midFar.isEmpty()) {
            return result;
        }

        int n = midFar.size();
        boolean[] visited = new boolean[n];
        Queue<Integer> queue = new ArrayDeque<>();

        for (int i = 0; i < n; i++) {
            if (visited[i]) {
                continue;
            }
            visited[i] = true;
            queue.add(i);

            List<WaypointManager.ActiveWaypoint> component = new ArrayList<>();
            AutopsyCause cause = midFar.get(i).finding().cause();

            while (!queue.isEmpty()) {
                int curIdx = queue.poll();
                WaypointManager.ActiveWaypoint cur = midFar.get(curIdx);
                component.add(cur);
                Vec3 curPos = Vec3.atCenterOf(cur.finding().primaryLocatePos());

                for (int j = 0; j < n; j++) {
                    if (visited[j]) {
                        continue;
                    }
                    WaypointManager.ActiveWaypoint cand = midFar.get(j);
                    if (cand.finding().cause() != cause) {
                        continue;
                    }
                    Vec3 candPos = Vec3.atCenterOf(cand.finding().primaryLocatePos());
                    if (curPos.distanceToSqr(candPos) <= CLUSTER_RADIUS_SQR) {
                        visited[j] = true;
                        queue.add(j);
                    }
                }
            }

            double sumX = 0.0;
            double sumY = 0.0;
            double sumZ = 0.0;
            ProviderTargetFinding representative = component.get(0).finding();

            for (WaypointManager.ActiveWaypoint member : component) {
                ProviderTargetFinding finding = member.finding();
                Vec3 anchor = labelAnchorOf(finding);
                sumX += anchor.x;
                sumY += anchor.y;
                sumZ += anchor.z;
                if (finding.priority() > representative.priority()) {
                    representative = finding;
                }
            }

            int count = component.size();
            Vec3 centroid = new Vec3(sumX / count, sumY / count, sumZ / count);
            double dist = cameraPos.distanceTo(centroid);
            LodTier tier = dist > FAR_DISTANCE ? LodTier.FAR : LodTier.MID;
            result.add(new LabelCluster(representative, centroid, dist, count, tier));
        }

        return result;
    }

    private static Vec3 labelAnchorOf(ProviderTargetFinding finding) {
        BlockPos pos = finding.primaryLocatePos();
        return new Vec3(pos.getX() + 0.5, pos.getY() + LABEL_Y_OFFSET, pos.getZ() + 0.5);
    }

    private static float computeBillboardScale(double distance) {
        if (distance < CLOSE_DISTANCE) {
            return (float) Math.max(0.012, distance * 0.0024);
        }
        if (distance <= FAR_DISTANCE) {
            return (float) (0.0192 + (distance - CLOSE_DISTANCE) * 0.0022);
        }
        return (float) Math.min(0.45, 0.072 + (distance - FAR_DISTANCE) * 0.0021);
    }

    private static void drawPillBackdrop(
        Tesselator tesselator,
        Matrix4f matrix,
        float left,
        float top,
        float width,
        float height,
        int severityRgb
    ) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        float right = left + width;
        float bottom = top + height;
        float bodyLeft = left + PILL_ACCENT_W;

        // Left severity accent bar (2px)
        int accentArgb = 0xEE000000 | (severityRgb & 0xFFFFFF);
        emitColorQuad(buf, matrix, left, top, bodyLeft, bottom, accentArgb);

        // Top, bottom, and right 1px technical border strips
        emitColorQuad(buf, matrix, bodyLeft, top, right, top + 1.0F, PILL_BORDER_ARGB);
        emitColorQuad(buf, matrix, bodyLeft, bottom - 1.0F, right, bottom, PILL_BORDER_ARGB);
        emitColorQuad(buf, matrix, right - 1.0F, top + 1.0F, right, bottom - 1.0F, PILL_BORDER_ARGB);

        // Inner dark pill body
        emitColorQuad(buf, matrix, bodyLeft, top + 1.0F, right - 1.0F, bottom - 1.0F, PILL_BG_ARGB);

        drawMeshIfPresent(buf);
    }

    private static void drawAnimatedIconQuad(
        Tesselator tesselator,
        Matrix4f matrix,
        AutopsyIconSpec spec,
        long gameTicks,
        float x,
        float y,
        float size
    ) {
        int frame = spec.resolveFrame(gameTicks);
        float v0 = spec.v0(frame);
        float v1 = spec.v1(frame);

        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, spec.texture());

        BufferBuilder buf = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(matrix, x, y, 0.0F).setUv(0.0F, v0).setColor(255, 255, 255, 255);
        buf.addVertex(matrix, x, y + size, 0.0F).setUv(0.0F, v1).setColor(255, 255, 255, 255);
        buf.addVertex(matrix, x + size, y + size, 0.0F).setUv(1.0F, v1).setColor(255, 255, 255, 255);
        buf.addVertex(matrix, x + size, y, 0.0F).setUv(1.0F, v0).setColor(255, 255, 255, 255);

        drawMeshIfPresent(buf);
    }

    private static void emitColorQuad(
        BufferBuilder buf,
        Matrix4f matrix,
        float x0,
        float y0,
        float x1,
        float y1,
        int argb
    ) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        buf.addVertex(matrix, x0, y0, 0.0F).setColor(r, g, b, a);
        buf.addVertex(matrix, x0, y1, 0.0F).setColor(r, g, b, a);
        buf.addVertex(matrix, x1, y1, 0.0F).setColor(r, g, b, a);
        buf.addVertex(matrix, x1, y0, 0.0F).setColor(r, g, b, a);
    }

    private static void emitBlockWireBox(
        PoseStack.Pose pose,
        VertexConsumer consumer,
        BlockPos pos,
        Vec3 cameraPos,
        double outset,
        float r,
        float g,
        float b,
        float a
    ) {
        float minX = (float) (pos.getX() - cameraPos.x - outset);
        float minY = (float) (pos.getY() - cameraPos.y - outset);
        float minZ = (float) (pos.getZ() - cameraPos.z - outset);
        float maxX = (float) (pos.getX() + 1.0 - cameraPos.x + outset);
        float maxY = (float) (pos.getY() + 1.0 - cameraPos.y + outset);
        float maxZ = (float) (pos.getZ() + 1.0 - cameraPos.z + outset);

        // Bottom 4 edges
        emitLine(pose, consumer, minX, minY, minZ, maxX, minY, minZ, r, g, b, a);
        emitLine(pose, consumer, maxX, minY, minZ, maxX, minY, maxZ, r, g, b, a);
        emitLine(pose, consumer, maxX, minY, maxZ, minX, minY, maxZ, r, g, b, a);
        emitLine(pose, consumer, minX, minY, maxZ, minX, minY, minZ, r, g, b, a);

        // Top 4 edges
        emitLine(pose, consumer, minX, maxY, minZ, maxX, maxY, minZ, r, g, b, a);
        emitLine(pose, consumer, maxX, maxY, minZ, maxX, maxY, maxZ, r, g, b, a);
        emitLine(pose, consumer, maxX, maxY, maxZ, minX, maxY, maxZ, r, g, b, a);
        emitLine(pose, consumer, minX, maxY, maxZ, minX, maxY, minZ, r, g, b, a);

        // Vertical 4 edges
        emitLine(pose, consumer, minX, minY, minZ, minX, maxY, minZ, r, g, b, a);
        emitLine(pose, consumer, maxX, minY, minZ, maxX, maxY, minZ, r, g, b, a);
        emitLine(pose, consumer, maxX, minY, maxZ, maxX, maxY, maxZ, r, g, b, a);
        emitLine(pose, consumer, minX, minY, maxZ, minX, maxY, maxZ, r, g, b, a);
    }

    private static void emitFaceIndicatorSquare(
        PoseStack.Pose pose,
        VertexConsumer consumer,
        BlockPos pos,
        Vec3 cameraPos,
        Direction face,
        double outset,
        float r,
        float g,
        float b,
        float a
    ) {
        float x0 = (float) (pos.getX() + 0.24 - cameraPos.x);
        float y0 = (float) (pos.getY() + 0.24 - cameraPos.y);
        float z0 = (float) (pos.getZ() + 0.24 - cameraPos.z);
        float x1 = (float) (pos.getX() + 0.76 - cameraPos.x);
        float y1 = (float) (pos.getY() + 0.76 - cameraPos.y);
        float z1 = (float) (pos.getZ() + 0.76 - cameraPos.z);

        switch (face) {
            case DOWN -> {
                float y = (float) (pos.getY() - cameraPos.y - outset);
                emitRectLoopXZ(pose, consumer, x0, x1, z0, z1, y, r, g, b, a);
            }
            case UP -> {
                float y = (float) (pos.getY() + 1.0 - cameraPos.y + outset);
                emitRectLoopXZ(pose, consumer, x0, x1, z0, z1, y, r, g, b, a);
            }
            case NORTH -> {
                float z = (float) (pos.getZ() - cameraPos.z - outset);
                emitRectLoopXY(pose, consumer, x0, x1, y0, y1, z, r, g, b, a);
            }
            case SOUTH -> {
                float z = (float) (pos.getZ() + 1.0 - cameraPos.z + outset);
                emitRectLoopXY(pose, consumer, x0, x1, y0, y1, z, r, g, b, a);
            }
            case WEST -> {
                float x = (float) (pos.getX() - cameraPos.x - outset);
                emitRectLoopYZ(pose, consumer, y0, y1, z0, z1, x, r, g, b, a);
            }
            case EAST -> {
                float x = (float) (pos.getX() + 1.0 - cameraPos.x + outset);
                emitRectLoopYZ(pose, consumer, y0, y1, z0, z1, x, r, g, b, a);
            }
        }
    }

    private static void emitRectLoopXZ(
        PoseStack.Pose pose, VertexConsumer consumer,
        float x0, float x1, float z0, float z1, float y,
        float r, float g, float b, float a
    ) {
        emitLine(pose, consumer, x0, y, z0, x1, y, z0, r, g, b, a);
        emitLine(pose, consumer, x1, y, z0, x1, y, z1, r, g, b, a);
        emitLine(pose, consumer, x1, y, z1, x0, y, z1, r, g, b, a);
        emitLine(pose, consumer, x0, y, z1, x0, y, z0, r, g, b, a);
    }

    private static void emitRectLoopXY(
        PoseStack.Pose pose, VertexConsumer consumer,
        float x0, float x1, float y0, float y1, float z,
        float r, float g, float b, float a
    ) {
        emitLine(pose, consumer, x0, y0, z, x1, y0, z, r, g, b, a);
        emitLine(pose, consumer, x1, y0, z, x1, y1, z, r, g, b, a);
        emitLine(pose, consumer, x1, y1, z, x0, y1, z, r, g, b, a);
        emitLine(pose, consumer, x0, y1, z, x0, y0, z, r, g, b, a);
    }

    private static void emitRectLoopYZ(
        PoseStack.Pose pose, VertexConsumer consumer,
        float y0, float y1, float z0, float z1, float x,
        float r, float g, float b, float a
    ) {
        emitLine(pose, consumer, x, y0, z0, x, y1, z0, r, g, b, a);
        emitLine(pose, consumer, x, y1, z0, x, y1, z1, r, g, b, a);
        emitLine(pose, consumer, x, y1, z1, x, y0, z1, r, g, b, a);
        emitLine(pose, consumer, x, y0, z1, x, y0, z0, r, g, b, a);
    }

    private static boolean emitFlowShortArrow(
        PoseStack.Pose pose,
        VertexConsumer consumer,
        Vec3 cameraPos,
        Vec3 fromCenter,
        Vec3 toCenter,
        float startR, float startG, float startB,
        float endR, float endG, float endB,
        float alpha
    ) {
        Vec3 delta = toCenter.subtract(fromCenter);
        double dist = delta.length();
        if (dist < 0.1) {
            return false;
        }

        Vec3 dir = delta.scale(1.0 / dist);
        double trim = dist <= 1.5 ? 0.22 : 0.35;
        if (dist <= trim * 2.0 + 0.05) {
            trim = dist * 0.2;
        }

        Vec3 start = fromCenter.add(dir.scale(trim)).subtract(cameraPos);
        Vec3 tip = toCenter.subtract(dir.scale(trim)).subtract(cameraPos);
        double shaftLen = tip.distanceTo(start);
        if (shaftLen < 0.05) {
            return false;
        }

        // Shaft gradient from Fluix Purple (provider) to Severity color (target)
        emitGradientLine(
            pose,
            consumer,
            (float) start.x, (float) start.y, (float) start.z,
            (float) tip.x, (float) tip.y, (float) tip.z,
            startR, startG, startB, alpha,
            endR, endG, endB, alpha
        );

        // Camera-facing V-arrowhead so barbs never flatten edge-on
        Vec3 viewToTip = tip.scale(-1.0);
        Vec3 perp = dir.cross(viewToTip);
        if (perp.lengthSqr() < 1.0E-5) {
            Vec3 fallbackUp = Math.abs(dir.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
            perp = dir.cross(fallbackUp);
        }
        perp = perp.normalize();

        double headLen = Math.min(0.18, shaftLen * 0.36);
        double headSpread = headLen * 0.65;
        Vec3 barbBase = tip.subtract(dir.scale(headLen));
        Vec3 wingA = barbBase.add(perp.scale(headSpread));
        Vec3 wingB = barbBase.subtract(perp.scale(headSpread));

        emitLine(
            pose, consumer,
            (float) tip.x, (float) tip.y, (float) tip.z,
            (float) wingA.x, (float) wingA.y, (float) wingA.z,
            endR, endG, endB, alpha
        );
        emitLine(
            pose, consumer,
            (float) tip.x, (float) tip.y, (float) tip.z,
            (float) wingB.x, (float) wingB.y, (float) wingB.z,
            endR, endG, endB, alpha
        );
        return true;
    }

    private static void emitLine(
        PoseStack.Pose pose,
        VertexConsumer consumer,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float r, float g, float b, float a
    ) {
        emitGradientLine(pose, consumer, x1, y1, z1, x2, y2, z2, r, g, b, a, r, g, b, a);
    }

    private static void emitGradientLine(
        PoseStack.Pose pose,
        VertexConsumer consumer,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float r1, float g1, float b1, float a1,
        float r2, float g2, float b2, float a2
    ) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-6F) {
            return;
        }
        float nx = dx / len;
        float ny = dy / len;
        float nz = dz / len;

        consumer.addVertex(pose, x1, y1, z1).setColor(r1, g1, b1, a1).setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, x2, y2, z2).setColor(r2, g2, b2, a2).setNormal(pose, nx, ny, nz);
    }

    private static void drawMeshIfPresent(BufferBuilder builder) {
        MeshData mesh = builder.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static Component buildTranslatable(String key, List<String> args) {
        if (args == null || args.isEmpty()) {
            return Component.translatable(key);
        }
        return Component.translatable(key, args.toArray(Object[]::new));
    }

    private static float red(int rgb) {
        return ((rgb >> 16) & 0xFF) / 255.0F;
    }

    private static float green(int rgb) {
        return ((rgb >> 8) & 0xFF) / 255.0F;
    }

    private static float blue(int rgb) {
        return (rgb & 0xFF) / 255.0F;
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private enum LodTier {
        CLOSE,
        MID,
        FAR
    }

    private record LabelCluster(
        ProviderTargetFinding representative,
        Vec3 anchor,
        double distance,
        int count,
        LodTier tier
    ) {
    }
}
