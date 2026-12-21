package com.chum.addon.mixin;

import com.chum.addon.modules.WallTrail;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.systems.modules.Module;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModuleScreen.class, remap = false)
public abstract class WtBindMixin extends WindowScreen {
    @Shadow @Final public Module module;

    public WtBindMixin(GuiTheme theme, String title) {
        super(theme, title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void addBindBottomPadding(CallbackInfo ci) {
        if (!(this.module instanceof WallTrail wt)) return;

        Cell<?> lastSectionCell = findLastSection(window.cells);

        if (lastSectionCell != null && lastSectionCell.widget() instanceof WSection section) {
            lastSectionCell.padBottom(6);

            // 1. Restore saved open/collapsed state when opening the screen
            section.setExpanded(wt.bindSectionExpanded);

            // 2. Save state whenever the section is clicked
            Runnable oldAction = section.action;
            section.action = () -> {
                if (oldAction != null) oldAction.run();
                wt.bindSectionExpanded = section.isExpanded();
            };
        }
    }

    private Cell<?> findLastSection(Iterable<Cell<?>> cells) {
        Cell<?> last = null;
        for (Cell<?> cell : cells) {
            if (cell.widget() instanceof WSection) {
                last = cell;
            } else if (cell.widget() instanceof meteordevelopment.meteorclient.gui.widgets.containers.WContainer container) {
                Cell<?> inner = findLastSection(container.cells);
                if (inner != null) last = inner;
            }
        }
        return last;
    }
}

