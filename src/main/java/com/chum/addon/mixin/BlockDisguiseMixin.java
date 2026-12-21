package com.chum.addon.mixin;

import com.chum.addon.modules.BlockDisguise;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.WHorizontalSeparator;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList;
import meteordevelopment.meteorclient.systems.modules.Module;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@Mixin(value = ModuleScreen.class, remap = false)
public abstract class BlockDisguiseMixin extends WindowScreen {
    @Shadow @Final public Module module;

    public BlockDisguiseMixin(GuiTheme theme, String title) {
        super(theme, title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void buildBlockDisguiseLayout(CallbackInfo ci) {
        if (!(this.module instanceof BlockDisguise bd)) return;

        // Collect all 11 sections in order:
        // 0=Bedrock, 1=Ores, 2=Deepslate, 3=Nether, 4..7=Custom 1..4, 8=Profiles, 9=Reset, 10=Bind
        List<WSection> sections = new ArrayList<>();
        List<Cell<?>> sectionCells = new ArrayList<>();
        List<WContainer> sectionParents = new ArrayList<>();
        collectSections(window, sections, sectionCells, sectionParents);
        if (sections.size() < 11) return;

        // 1. Dividers between Bedrock, Ores, Deepslate Ores, Nether, and Custom 1-4
        for (int i = 1; i <= 7; i++) {
            if (i == 1) {
                insertDividerBefore(sectionParents.get(i), sectionCells.get(i), -4.75, 7.75); // <-- ONLY Bedrock -> Ores divider
            } else {
                insertDividerBefore(sectionParents.get(i), sectionCells.get(i), -5.5, 9.75); // <-- All other dividers
            }
        }

        // 2. Dividers above Profiles (between Custom 4 & Profiles) and above Bind (between Reset & Bind)
        padStandaloneSeparators(window.cells, -3.75, 0.5); // <-- Divider spacing

        // 3. Bedrock, Ores, Deepslate Ores, Nether internal padding & saved collapse states
        padVisibleSection(sections.get(0), sectionCells.get(0), 8.5, 12); // <-- Bedrock top & bottom spacing
        hookSectionState(sections.get(0), () -> bd.bedrockExpanded, val -> bd.bedrockExpanded = val);

        padVisibleSection(sections.get(1), sectionCells.get(1), 8.5, 12); // <-- Ores top & bottom spacing
        hookSectionState(sections.get(1), () -> bd.oresExpanded, val -> bd.oresExpanded = val);

        padVisibleSection(sections.get(2), sectionCells.get(2), 8.5, 12); // <-- Deepslate Ores top & bottom spacing
        hookSectionState(sections.get(2), () -> bd.deepslateOresExpanded, val -> bd.deepslateOresExpanded = val);

        padVisibleSection(sections.get(3), sectionCells.get(3), 8.5, 12); // <-- Nether top & bottom spacing //<-- BOTTOM WORKS FINE BUT TOP IS MESSY
        hookSectionState(sections.get(3), () -> bd.netherExpanded, val -> bd.netherExpanded = val);

        // 4. Custom 1-4 internal padding & saved collapse states
        for (int c = 0; c < bd.customRules.size(); c++) {
            final int idx = c;
            WSection customSec = sections.get(4 + c);
            Cell<?> customCell = sectionCells.get(4 + c);
            padSection(customSec, customCell, 19, 14); // <-- Custom 1-4 top & bottom spacing
            hookSectionState(customSec, () -> bd.customRules.get(idx).expanded, val -> {
                bd.customRules.get(idx).expanded = val;
                bd.customRules.get(idx).group.sectionExpanded = val;
            });
        }

        // 5. Bind internal padding & saved collapse state
        WSection bindSec = sections.get(10);
        Cell<?> bindCell = sectionCells.get(10);
        padSection(bindSec, bindCell, 19.75, 9.5); // <-- Bind top & bottom spacing
        hookSectionState(bindSec, () -> bd.bindExpanded, val -> bd.bindExpanded = val);
    }

    private void insertDividerBefore(WContainer parent, Cell<?> targetCell, double top, double bottom) {
        int idx = parent.cells.indexOf(targetCell);
        if (idx != -1) {
            Cell<?> sepCell = parent.add(theme.horizontalSeparator()).expandX();
            parent.cells.remove(sepCell);
            parent.cells.add(idx, sepCell);
            sepCell.padTop(top).padBottom(bottom);
        }
    }

    private int separatorIndex = 0;

    private void padStandaloneSeparators(Iterable<Cell<?>> cells, double top, double bottom) {
        for (Cell<?> cell : cells) {
            if (cell.widget() instanceof WHorizontalSeparator) {
                separatorIndex++;
                if (separatorIndex == 8) {
                    cell.padTop(top).padBottom(bottom); // Only pads the divider above Profiles
                }
            } else if (cell.widget() instanceof WContainer container && !(container instanceof WSection)) {
                padStandaloneSeparators(container.cells, top, bottom);
            }
        }
    }

    private void padSection(WSection section, Cell<?> outerCell, double top, double bottom) {
        if (section.cells.size() > 1 && section.cells.get(1).widget() instanceof WContainer body && !body.cells.isEmpty()) {
            for (Cell<?> cell : body.cells) {
                cell.padTop(top);
                // Every setting row ends with its [C] reset WButton — stop right after Row 1's reset button!
                if (cell.widget() instanceof meteordevelopment.meteorclient.gui.widgets.pressable.WButton) {
                    break;
                }
            }
        }
        outerCell.padBottom(bottom);
    }

    private void padVisibleSection(WSection section, Cell<?> outerCell, double top, double bottom) {
        if (section.cells.size() > 1 && top > 0) {
            try {
                WWidget originalBody = section.cells.get(1).widget();

                WVerticalList paddedWrapper = theme.verticalList();
                paddedWrapper.add(originalBody).expandX().padTop(top);

                section.cells.remove(1);
                section.add(paddedWrapper).expandX();

                for (Field f : WSection.class.getDeclaredFields()) {
                    if (WWidget.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        if (f.get(section) == originalBody) {
                            f.set(section, paddedWrapper);
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        outerCell.padBottom(bottom);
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
}
