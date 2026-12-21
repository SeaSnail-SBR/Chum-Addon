package com.chum.addon.mixin;

import com.chum.addon.modules.SlowWalkSneak;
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

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@Mixin(value = ModuleScreen.class, remap = false)
public abstract class SlowWalkMixin extends WindowScreen {
    @Shadow @Final public Module module;

    public SlowWalkMixin(GuiTheme theme, String title) {
        super(theme, title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void addSlowWalkPadding(CallbackInfo ci) {
        if (!(this.module instanceof SlowWalkSneak sws)) return;

        // Collect all 3 sections and their matching cells/parents
        List<WSection> sections = new ArrayList<>();
        List<Cell<?>> sectionCells = new ArrayList<>();
        List<WContainer> sectionParents = new ArrayList<>();
        collectSections(window, sections, sectionCells, sectionParents);
        if (sections.size() < 3) return;

        WSection general = sections.get(0);
        WSection auto = sections.get(1);
        WSection bind = sections.get(2);

        Cell<?> generalCell = sectionCells.get(0);
        Cell<?> autoCell = sectionCells.get(1);
        WContainer autoParent = sectionParents.get(1);
        Cell<?> bindCell = sectionCells.get(2);

        // 1. Insert & pad Divider #1 (between General and Auto Movement)
        int autoIndex = autoParent.cells.indexOf(autoCell);
        if (autoIndex != -1) {
            Cell<?> divider1Cell = autoParent.add(theme.horizontalSeparator()).expandX();
            autoParent.cells.remove(divider1Cell);
            autoParent.cells.add(autoIndex, divider1Cell);
            divider1Cell.padTop(-2.85).padBottom(5.75); // <-- Divider #1 spacing
        }

        // 2. Pad Divider #2 (between Auto Movement and Bind)
        Cell<?> divider2Cell = findLastBlankSeparator(window.cells);
        if (divider2Cell != null) {
            divider2Cell.padTop(0.0).padBottom(0.75); // <-- Divider #2 spacing
        }

        // 3. General section: top padding inside table, bottom padding on outer cell (prevents overhang!)
        padTableSection(general, 14, 0);
        generalCell.padBottom(10); // <-- Space below General without overflowing WSection
        hookSectionState(general, () -> sws.generalExpanded, val -> sws.generalExpanded = val);

        // 4. Auto Movement section: top padding inside table, bottom padding on outer cell
        padTableSection(auto, 12, 0);
        autoCell.padBottom(5.5);
        hookSectionState(auto, () -> sws.autoExpanded, val -> sws.autoExpanded = val);

        // 5. Bind section: internal padding + save/restore state
        if (bind.cells.size() > 1 && bind.cells.get(1).widget() instanceof WContainer body && !body.cells.isEmpty()) {
            body.cells.get(0).padTop(6);
        }
        bindCell.padBottom(6);
        hookSectionState(bind, () -> sws.bindExpanded, val -> sws.bindExpanded = val);
    }

    private void padTableSection(WSection section, double top, double bottom) {
        for (Cell<?> cell : section.cells) {
            if (cell.widget() instanceof WTable table && !table.cells.isEmpty()) {
                table.cells.get(0).padTop(top);
                table.cells.get(table.cells.size() - 1).padBottom(bottom);
                break;
            }
        }
    }

    private void hookSectionState(WSection section, BooleanSupplier getter, Consumer<Boolean> setter) {
        section.setExpanded(getter.getAsBoolean());
        Runnable oldAction = section.action;
        section.action = () -> {
            if (oldAction != null) oldAction.run();
            setter.accept(section.isExpanded());
        };
    }

    private void collectSections(WContainer parent, List<WSection> sections, List<Cell<?>> cells, List<WContainer> parents) {
        for (Cell<?> cell : parent.cells) {
            if (cell.widget() instanceof WSection section) {
                sections.add(section);
                cells.add(cell);
                parents.add(parent);
            } else if (cell.widget() instanceof WContainer container) {
                collectSections(container, sections, cells, parents);
            }
        }
    }

    private Cell<?> findLastBlankSeparator(Iterable<Cell<?>> cells) {
        Cell<?> last = null;
        for (Cell<?> cell : cells) {
            if (cell.widget() instanceof WHorizontalSeparator) {
                last = cell;
            } else if (cell.widget() instanceof WContainer container && !(container instanceof WSection)) {
                Cell<?> inner = findLastBlankSeparator(container.cells);
                if (inner != null) last = inner;
            }
        }
        return last;
    }
}
