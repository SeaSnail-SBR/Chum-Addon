package com.chum.addon.mixin;


import com.chum.addon.modules.AutoCampfire;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.WHorizontalSeparator;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.systems.modules.Module;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModuleScreen.class, remap = false)
public abstract class CampfireMixin extends WindowScreen {
    @Shadow @Final public Module module;

    public CampfireMixin(GuiTheme theme, String title) {
        super(theme, title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void addCampfirePadding(CallbackInfo ci) {
        if (!(this.module instanceof AutoCampfire ac)) return;

        // 1. Padding for the standalone divider above Bind
        Cell<?> separatorCell = findBlankSeparator(window.cells);
        if (separatorCell != null) {
            separatorCell.padTop(3.75).padBottom(0.5);
        }

        // 2. General section: padding + save/restore expanded state
        WSection generalSection = findFirstSection(window.cells);
        if (generalSection != null) {
            for (Cell<?> cell : generalSection.cells) {
                if (cell.widget() instanceof WTable table && !table.cells.isEmpty()) {
                    table.cells.get(0).padTop(22);
                    table.cells.get(table.cells.size() - 1).padBottom(10);
                    break;
                }
            }

            // Restore & save General state
            generalSection.setExpanded(ac.generalExpanded);
            Runnable oldGeneralAction = generalSection.action;
            generalSection.action = () -> {
                if (oldGeneralAction != null) oldGeneralAction.run();
                ac.generalExpanded = generalSection.isExpanded();
            };
        }

        // 3. Bind section: padding + save/restore expanded state
        Cell<?> bindSectionCell = findLastSectionCell(window.cells);
        if (bindSectionCell != null && bindSectionCell.widget() instanceof WSection bindSection && bindSection != generalSection) {
            if (bindSection.cells.size() > 1 && bindSection.cells.get(1).widget() instanceof WContainer body && !body.cells.isEmpty()) {
                body.cells.get(0).padTop(6); // <-- Set your exact Bind top padding here
            }
            bindSectionCell.padBottom(6); // <-- Set your exact Bind bottom padding here

            // Restore & save Bind state
            bindSection.setExpanded(ac.bindExpanded);
            Runnable oldBindAction = bindSection.action;
            bindSection.action = () -> {
                if (oldBindAction != null) oldBindAction.run();
                ac.bindExpanded = bindSection.isExpanded();
            };
        }
    }


    private Cell<?> findBlankSeparator(Iterable<Cell<?>> cells) {
        for (Cell<?> cell : cells) {
            if (cell.widget() instanceof WHorizontalSeparator) {
                return cell;
            } else if (cell.widget() instanceof WContainer container && !(container instanceof WSection)) {
                Cell<?> inner = findBlankSeparator(container.cells);
                if (inner != null) return inner;
            }
        }
        return null;
    }

    private WSection findFirstSection(Iterable<Cell<?>> cells) {
        for (Cell<?> cell : cells) {
            if (cell.widget() instanceof WSection section) {
                return section;
            } else if (cell.widget() instanceof WContainer container) {
                WSection inner = findFirstSection(container.cells);
                if (inner != null) return inner;
            }
        }
        return null;
    }

    private void padSectionTable(WSection section, double top, double bottom) {
        if (section.cells.size() > 1 && section.cells.get(1).widget() instanceof WContainer body && !body.cells.isEmpty()) {
            body.cells.get(0).padTop(top);

            Cell<?> lastCell = body.cells.get(body.cells.size() - 1);
            lastCell.padBottom(bottom);

            // If the bottom row is a nested container/table (like Bind's settings table), pad its last cell too
            if (lastCell.widget() instanceof WContainer inner && !inner.cells.isEmpty()) {
                inner.cells.get(inner.cells.size() - 1).padBottom(bottom);
            }
        }
    }

    private Cell<?> findLastSectionCell(Iterable<Cell<?>> cells) {
        Cell<?> last = null;
        for (Cell<?> cell : cells) {
            if (cell.widget() instanceof WSection) {
                last = cell;
            } else if (cell.widget() instanceof WContainer container) {
                Cell<?> inner = findLastSectionCell(container.cells);
                if (inner != null) last = inner;
            }
        }
        return last;
    }

}
