package com.chum.addon.mixin;


import com.chum.addon.modules.FloorMaster;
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
public abstract class FMheaderMixin extends WindowScreen {
    @Shadow
    @Final
    private Module module;

    public FMheaderMixin(GuiTheme theme, String title) {
        super(theme, title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void onInitWidgetsTail(CallbackInfo ci) {
        if (!(this.module instanceof FloorMaster || this.module instanceof WallTrail)) return; //<-- UPDATED FOR WALLTRAIL

        Cell<?> sepCell = add(theme.horizontalSeparator()) //<-- ABOVE LEGEND SECTION
            .expandX()
            .padTop(11.5)        //(6)->default
            .padBottom(4.75);   //(4)->default

        // WWindow stores its body widgets inside its inner container (or directly in window.cells)
        // Find which container actually received sepCell and move it right above the settings widget
        var targetList = window.cells;
        if (!targetList.contains(sepCell) && window.cells.size() > 1 && window.cells.get(1).widget() instanceof meteordevelopment.meteorclient.gui.widgets.containers.WContainer body) {
            targetList = body.cells;
        }

        int sepIndex = targetList.indexOf(sepCell);
        // Walk backwards to place it right above the settings container (index 2: after description and "From: ...")
        if (sepIndex > 2) {
            targetList.remove(sepCell);
            targetList.add(2, sepCell);

            //--- NEW LEGEND SECTION + SECOND DIVIDER (FLOORMASTER ONLY) ---\\
            if (this.module instanceof FloorMaster fm) {
                Cell<WSection> legendCell = add(theme.section("Legend", fm.legendSectionExpanded)).expandX().padTop(-0);
                WSection legendSection = legendCell.widget();
                legendSection.action = () -> fm.legendSectionExpanded = legendSection.isExpanded();

                var legendContent = legendSection.add(theme.verticalList()).expandX().padBottom(8.75).padTop(9.25).widget();  //<-- INSIDE THE LEGEND SECTION

                legendContent.add(theme.label("Stairs/Trapdoors: [F], [K], [L], [R]"));
                legendContent.add(theme.label("Slabs/Trapdoors:  [B], [T]"));
                legendContent.add(theme.label("     Trapdoors:   [O], [C]")).padLeft(26);
//                legendContent.add(theme.label("Logs/Pillars: [Y], [F], [S]")).padLeft(6);

                // Replace line 64 with a horizontal row so only [Y], [F], [S] moves right:
                var logsRow = legendContent.add(theme.horizontalList()).widget();
                logsRow.add(theme.label("Logs/Pillars:")).padLeft(9);
                logsRow.add(theme.label("[Y], [F], [S]")).padLeft(47);

                legendContent.add(theme.label(""));
                legendContent.add(theme.label("  (Y=Up/Down | F=Forward, K=Backward | S=Side)"));
                legendContent.add(theme.label("   (B=Bottom, T=Top | L=Left, R=Right)"));
                legendContent.add(theme.label("    (O=Open, C=Closed)"));

                Cell<?> sep2Cell = add(theme.horizontalSeparator()).expandX().padBottom(5.2).padTop(4.2); //<-- BELOW LEGEND SECTION

                // Move Legend to index 3 and second divider to index 4 (right above General)
                targetList.remove(legendCell);
                targetList.add(3, legendCell);

                targetList.remove(sep2Cell);
                targetList.add(4, sep2Cell);
            }
            //--- END NEW LEGEND SECTION + SECOND DIVIDER ---\\

            // Save & restore the "Bind" section's expanded/collapsed state (always the last WSection in targetList)
            meteordevelopment.meteorclient.gui.widgets.containers.WSection bindSection = null;
            for (Cell<?> cell : targetList) {
                if (cell.widget() instanceof meteordevelopment.meteorclient.gui.widgets.containers.WSection section) {
                    bindSection = section;
                }
            }

            //-- UPDATED FOR WALL TRAIL SAVES
            if (bindSection != null) {
                final var section = bindSection;
                if (this.module instanceof FloorMaster fm) {
                    section.setExpanded(fm.bindSectionExpanded);
                    section.action = () -> fm.bindSectionExpanded = section.isExpanded();
                } else if (this.module instanceof WallTrail wt) {
                    section.setExpanded(wt.bindSectionExpanded);
                    section.action = () -> wt.bindSectionExpanded = section.isExpanded();
                }
            }
        }
    }

}
