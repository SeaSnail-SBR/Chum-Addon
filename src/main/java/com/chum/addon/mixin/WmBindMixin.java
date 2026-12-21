package com.chum.addon.mixin;

import com.chum.addon.modules.WallMiner;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.systems.modules.Module;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModuleScreen.class, remap = false)
public abstract class WmBindMixin extends WindowScreen {
    @Shadow @Final public Module module;

    public WmBindMixin(GuiTheme theme, String title) {
        super(theme, title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void onWallMinerInitWidgets(CallbackInfo ci) {
        if (!(this.module instanceof WallMiner wm)) return;

        Cell<?> lastSectionCell = findLastSection(window.cells);

        if (lastSectionCell != null && lastSectionCell.widget() instanceof WSection section) {
            wm.bindSection = section;
            lastSectionCell.padBottom(6);

            // Add inner padding to the rows inside the Bind section (skipping index 0, the header bar)
            for (int i = 1; i < section.cells.size(); i++) {
                section.cells.get(i).padHorizontal(4).padVertical(2);
            }

            // 1. Restore saved open/collapsed state when opening the screen
            section.setExpanded(wm.bindExpanded);

            // 2. Save state whenever the section header is clicked
            Runnable oldAction = section.action;
            section.action = () -> {
                if (oldAction != null) oldAction.run();
                wm.bindExpanded = section.isExpanded();
            };
        }
    }

    private Cell<?> findLastSection(Iterable<Cell<?>> cells) {
        Cell<?> last = null;
        for (Cell<?> cell : cells) {
            if (cell.widget() instanceof WSection) {
                last = cell;
            } else if (cell.widget() instanceof WContainer container) {
                Cell<?> inner = findLastSection(container.cells);
                if (inner != null) last = inner;
            }
        }
        return last;
    }
}

