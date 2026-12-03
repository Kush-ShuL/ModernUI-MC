/*
 * Modern UI.
 * Copyright (C) 2025 BloCamLimb. All rights reserved.
 *
 * Modern UI is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * Modern UI is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with Modern UI. If not, see <https://www.gnu.org/licenses/>.
 */

package icyllis.modernui.mc.text.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import icyllis.modernui.mc.text.GlyphManager;
import icyllis.modernui.mc.text.ModernFontAtlas;
import icyllis.modernui.mc.text.ModernPreparedText;
import icyllis.modernui.mc.text.TextRenderType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GlyphRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiRenderer.class)
public class MixinGuiRenderer {

    @Shadow
    @Final
    GuiRenderState renderState;

    /**
     * @author BloCamLimb
     * @reason Modern Text Engine
     */
    @Overwrite
    private void prepareText() {
        renderState.forEachText(guiTextRenderState -> {
            Matrix3x2f pose = guiTextRenderState.pose;
            ScreenRectangle scissor = guiTextRenderState.scissor;
            Font.PreparedText preparedText = guiTextRenderState.ensurePrepared();
            if (preparedText instanceof ModernPreparedText) {
                ((ModernPreparedText) preparedText).submitRuns(renderState, pose, scissor);
            } else {
                // some mods subclass GuiTextRenderState to return a custom PreparedText,
                // fallback to vanilla logic
                preparedText.visit(new Font.GlyphVisitor() {
                    @Override
                    public void acceptGlyph(TextRenderable glyph) {
                        renderState.submitGlyphToCurrentLayer(new GlyphRenderState(pose, glyph, scissor));
                    }

                    @Override
                    public void acceptEffect(TextRenderable glyph) {
                        renderState.submitGlyphToCurrentLayer(new GlyphRenderState(pose, glyph, scissor));
                    }
                });
            }
        });
    }

    @WrapOperation(method = "executeDraw", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderPass;drawIndexed(IIII)V"))
    private void modernui$drawGuiText(RenderPass pass, int baseVertex, int firstIndex, int indexCount,
                                      int instanceCount, Operation<Void> draw, @Local RenderPipeline pipeline) {
        if (pipeline == TextRenderType.PIPELINE_GUI_SDF &&
                GlyphManager.getInstance().getFontTexture() instanceof ModernFontAtlas atlas) {
            atlas.setSdfSampling(true);
            try {
                draw.call(pass, baseVertex, firstIndex, indexCount, instanceCount);
            } finally {
                atlas.setSdfSampling(false);
            }
        } else {
            draw.call(pass, baseVertex, firstIndex, indexCount, instanceCount);
        }
    }
}
