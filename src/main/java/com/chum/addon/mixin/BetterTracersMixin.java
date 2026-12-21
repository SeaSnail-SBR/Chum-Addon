package com.chum.addon.mixin;

import com.chum.addon.modules.BetterTracers;
import com.chum.addon.modules.TracerGroup;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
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
public abstract class BetterTracersMixin extends WindowScreen {
    @Shadow @Final public Module module;

    public BetterTracersMixin(GuiTheme theme, String title) {
        super(theme, title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void buildBetterTracersLayout(CallbackInfo ci) {
        if (!(this.module instanceof BetterTracers bt)) return;

        // Collect all 9 sections in exact order: 0 = Profiles, 1..7 = Alpha, Omega, 8 = Bind
        List<WSection> sections = new ArrayList<>();
        List<Cell<?>> sectionCells = new ArrayList<>();
        List<WContainer> sectionParents = new ArrayList<>();
        collectSections(window, sections, sectionCells, sectionParents);
        if (sections.size() < 9) return;

        // 1. Populate the native "Profiles" section at index 0
        WSection profilesSection = sections.get(0);
        Cell<?> profilesCell = sectionCells.get(0);
        populateProfilesSection(profilesSection, bt);
        padSection(profilesSection, profilesCell, 8, 14);  //inside the profiles section
        hookSectionState(profilesSection, () -> bt.profilesExpanded, val -> bt.profilesExpanded = val);

        // 2. Insert a padded divider before every section after Profiles (Alpha, Omega + Bind)
        for (int i = 1; i < sections.size(); i++) {
            WContainer parent = sectionParents.get(i);
            Cell<?> targetCell = sectionCells.get(i);
            int idx = parent.cells.indexOf(targetCell);
            if (idx != -1) {
                Cell<?> sepCell = parent.add(theme.horizontalSeparator()).expandX();
                parent.cells.remove(sepCell);
                parent.cells.add(idx, sepCell);
                sepCell.padTop(-6.85).padBottom(3.75); // <-- Divider spacing between all sections
            }
        }

        // 3. Apply internal padding & collapse state saving to all 7 TracerGroups (indices 1..7)
        List<TracerGroup> groups = bt.getGroups();
        for (int g = 0; g < groups.size(); g++) {
            TracerGroup group = groups.get(g);
            WSection groupSection = sections.get(g + 1);
            Cell<?> groupCell = sectionCells.get(g + 1);

            padSection(groupSection, groupCell, 5.75, 14); // <-- Group top & bottom spacing //bottom affects inner & outer apparently
            hookSectionState(groupSection, () -> group.expanded, val -> group.expanded = val);
        }

        // 4. Apply internal padding & collapse state saving to Bind (index 8)
        WSection bindSection = sections.get(8);
        Cell<?> bindCell = sectionCells.get(8);
        padSection(bindSection, bindCell, 11, 9); // <-- Bind top & bottom inner spacing
        hookSectionState(bindSection, () -> bt.bindExpanded, val -> bt.bindExpanded = val);
    }

    private void populateProfilesSection(WSection section, BetterTracers bt) {
        WTable table = section.add(theme.table()).expandX().widget();

        // Row 1: Profile Name input + Save button
        table.add(theme.label("Name:"));
        WTextBox nameBox = table.add(theme.textBox(bt.selectedProfile)).minWidth(140).expandX().widget();
        WButton saveBtn = table.add(theme.button("Save")).widget();
        saveBtn.action = () -> {
            bt.saveProfile(nameBox.get());
            reload();
        };
        table.row();

        // Row 2: Saved Profiles dropdown + Load & Delete buttons
        List<String> profiles = bt.getProfileNames();
        if (profiles.isEmpty()) profiles.add("None");
        String initial = profiles.contains(bt.selectedProfile) ? bt.selectedProfile : profiles.get(0);

        table.add(theme.label("Saved:"));
        WDropdown<String> dropdown = table.add(theme.dropdown(profiles.toArray(new String[0]), initial)).expandX().widget();

        WHorizontalList btnList = table.add(theme.horizontalList()).widget();
        WButton loadBtn = btnList.add(theme.button("Load")).widget();
        loadBtn.action = () -> {
            String picked = dropdown.get();
            if (!"None".equals(picked)) {
                bt.loadProfile(picked);
                reload();
            }
        };

        WButton deleteBtn = btnList.add(theme.button("Delete")).widget();
        deleteBtn.action = () -> {
            String picked = dropdown.get();
            if (!"None".equals(picked)) {
                bt.deleteProfile(picked);
                reload();
            }
        };
    }

    private void padSection(WSection section, Cell<?> outerCell, double top, double bottom) {
        if (section.cells.size() > 1 && section.cells.get(1).widget() instanceof WContainer body && !body.cells.isEmpty()) {
            body.cells.get(0).padTop(top);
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
