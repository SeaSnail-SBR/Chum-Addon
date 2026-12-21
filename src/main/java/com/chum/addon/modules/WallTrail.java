package com.chum.addon.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.screens.settings.BlockListSettingScreen;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import java.util.*;


//--- NEW ROTATION OPTIONS ---\\
public class WallTrail extends Module {
    private boolean sectionExpanded;


    public enum RelativeFacing {
        FRONT("[F]", "Front"),
        BACK("[K]", "Back"),
        LEFT("[L]", "Left"),
        RIGHT("[R]", "Right");

        public final String shortLabel;
        public final String fullLabel;

        RelativeFacing(String shortLabel, String fullLabel) {
            this.shortLabel = shortLabel;
            this.fullLabel = fullLabel;
        }

        public RelativeFacing next() {
            return values()[(this.ordinal() + 1) % values().length];
        }
    }

    public enum PillarOrientation {
        VERTICAL("[Y]", "Vertical (Y)"),
        FORWARD("[F]", "Forward (Trail)"),
        SIDEWAYS("[S]", "Sideways (Wall)");

        public final String shortLabel;
        public final String fullLabel;

        PillarOrientation(String shortLabel, String fullLabel) {
            this.shortLabel = shortLabel;
            this.fullLabel = fullLabel;
        }

        public PillarOrientation next() {
            return values()[(this.ordinal() + 1) % values().length];
        }
    }
//--- END NEW ROTATION OPTIONS ---\\

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgStorage = settings.createGroup("Matrix Storage");  //- ADD FALSE TO END "", false -\\

    //--- NEW DELAY PLACEMENT TOGGLE/SLIDER ---\\
    // 1. The toggle button for the delay
    private final Setting<Boolean> useSpacing = sgGeneral.add(new BoolSetting.Builder()
        .name("use-spacing")
        .description("Leaves an empty block gap between placed wall slices.")
        .defaultValue(false)
        .build()
    );

    // 2. The slider (only appears when 'use-delay' is toggled on)
    private final Setting<Integer> spacing = sgGeneral.add(new IntSetting.Builder()
        .name("spacing")
        .description("Number of empty blocks to skip between each placement.")
        .defaultValue(0)  //-- default is 1
        .min(0)          //--- default is 1
        .sliderMax(10) // Sets the visual maximum of the UI slider / default 10
        .build()
    );
//--- END NEW DELAY PLACEMENT TOGGLE/SLIDER ---\\

    //-- 1. Added the Walk Forward checkbox setting here --\\
    private final Setting<Boolean> walkForward = sgGeneral.add(new BoolSetting.Builder()
        .name("walk-forward")
        .description("Automatically walk forward while this module is active.")
        .defaultValue(false)
        .build()
    );

    // Counter variable to track elapsed ticks
    private int blocksSkipped = 0;

    //-- 2. Added a Master Over-Ride --\\
    private final BlockListSetting masterOverride = (BlockListSetting) sgGeneral.add(new BlockListSetting.Builder()  //- CHANGE sgGeneral TO sgStorage -\\
        .name("master-override")
        .description("Master block override. If empty, the module uses the individual grid settings below.")
        .defaultValue(Collections.emptyList())
        .visible(() -> false) // <-- Hides it from the General section while still saving to config
        .build()                //--- IS IN THE MASTER SECTION ---\\
    );

    //--- NEW REMEMBERS DROPDOWN SAVE STATE OF OPEN - COLLAPSED ---\\
    private final Setting<Boolean> masterExpanded = sgGeneral.add(new BoolSetting.Builder()
        .name("master-expanded")
        .defaultValue(true)
        .visible(() -> false)
        .build()
    );

    private final Setting<Boolean> legend1Expanded = sgGeneral.add(new BoolSetting.Builder()
        .name("legend-1-expanded")
        .defaultValue(true)
        .visible(() -> false)
        .build()
    );

    private final Setting<Boolean> legend2Expanded = sgGeneral.add(new BoolSetting.Builder()
        .name("legend-2-expanded")
        .defaultValue(true)
        .visible(() -> false)
        .build()
    );

    private final Setting<Boolean> profileSectionExpanded = sgGeneral.add(new BoolSetting.Builder()
        .name("profile-section-expanded")
        .defaultValue(true)
        .visible(() -> false)
        .build()
    );
//--- NEW REMEMBERS DROPDOWN SAVE STATE OF OPEN - COLLAPSED ---\\

    //--- NEW ROTATION OPTIONS ---\\
    private final Setting<Boolean> masterTopHalf = sgGeneral.add(new BoolSetting.Builder()
        .name("master-top-half")
        .description("Places the master override slab/stair/trapdoor on the top half if true, or bottom half if false.")
        .defaultValue(false)
        .visible(() -> isHalfBlockSelected(masterOverride))
        .build()
    );

    private final Setting<RelativeFacing> masterFacing = sgGeneral.add(new EnumSetting.Builder<RelativeFacing>()
        .name("master-stair-facing")
        .description("Horizontal facing direction for master override stairs/trapdoors relative to your walk direction.")
        .defaultValue(RelativeFacing.FRONT)
        .visible(() -> isHorizontalFacingSelected(masterOverride))
        .build()
    );

    private final Setting<Boolean> masterTrapdoorOpen = sgGeneral.add(new BoolSetting.Builder()
        .name("master-trapdoor-open")
        .description("Automatically flips master override trapdoors open (vertical) after placement.")
        .defaultValue(false)
        .visible(() -> isTrapdoorSelected(masterOverride))
        .build()
    );

    private final Setting<PillarOrientation> masterPillarAxis = sgGeneral.add(new EnumSetting.Builder<PillarOrientation>()
        .name("master-pillar-axis")
        .description("Axis orientation for master override logs/pillars.")
        .defaultValue(PillarOrientation.VERTICAL)
        .visible(() -> isPillarSelected(masterOverride))
        .build()
    );

    @SuppressWarnings("unchecked")
    private final Setting<Boolean>[] matrixSettings = new Setting[49];
    private final BlockListSetting[] gridBlocks = new BlockListSetting[49];

    //--- NEW ROTATION OPTIONS ---\\
    @SuppressWarnings("unchecked")
    private final Setting<Boolean>[] topHalfSettings = new Setting[49];
    @SuppressWarnings("unchecked")
    private final Setting<RelativeFacing>[] facingSettings = new Setting[49];
    @SuppressWarnings("unchecked")
    private final Setting<Boolean>[] trapdoorOpenSettings = new Setting[49];
    @SuppressWarnings("unchecked")
    private final Setting<PillarOrientation>[] pillarAxisSettings = new Setting[49];
//--- END NEW ROTATION OPTIONS ---\\

    //--- NEW ROTATION OPTIONS ---\\
    public boolean bindSectionExpanded = false;

    private record CellPreset(
        boolean enabled,
        List<Block> blocks,
        boolean topHalf,
        RelativeFacing facing,
        boolean trapdoorOpen,
        PillarOrientation pillarAxis
    ) {}

    private final Map<String, List<CellPreset>> savedProfiles = new LinkedHashMap<>();
    private String selectedProfile = "";
//--- END NEW ROTATION OPTIONS ---\\

    private final WCheckbox[] uiCheckboxCache = new WCheckbox[49];

    public WallTrail(Category category) {
        super(category, "WallTrail", "Builds a customizable 7x7 wall behind you as you walk. \n"
            + "|\n"
        );

        for (int i = 0; i < 49; i++) {
            int row = (i / 7) + 1;
            int col = (i % 7) + 1;
            String label = "R" + row + " C" + col;

            matrixSettings[i] = sgStorage.add(new BoolSetting.Builder()
                .name("matrix-" + row + "-" + col)
                .description("Toggle for " + label)
                .defaultValue(true)
                .visible(() -> false)
                .build()
            );

            gridBlocks[i] = (BlockListSetting) sgStorage.add(new BlockListSetting.Builder()
                .name("block-" + row + "-" + col)
                .description("Set individual block type for " + label)
                .defaultValue(Collections.emptyList())
                .visible(() -> false)
                .build()
            );

//--- NEW ROTATION OPTIONS ---\\
            topHalfSettings[i] = sgStorage.add(new BoolSetting.Builder()
                .name("top-half-" + row + "-" + col)
                .description("Top half toggle (slabs/stairs/trapdoors) for " + label)
                .defaultValue(false)
                .visible(() -> false)
                .build()
            );

            facingSettings[i] = sgStorage.add(new EnumSetting.Builder<RelativeFacing>()
                .name("facing-" + row + "-" + col)
                .description("Stair/Trapdoor facing orientation for " + label)
                .defaultValue(RelativeFacing.FRONT)
                .visible(() -> false)
                .build()
            );

            trapdoorOpenSettings[i] = sgStorage.add(new BoolSetting.Builder()
                .name("trapdoor-open-" + row + "-" + col)
                .description("Open/Closed toggle for trapdoors in " + label)
                .defaultValue(false)
                .visible(() -> false)
                .build()
            );

            pillarAxisSettings[i] = sgStorage.add(new EnumSetting.Builder<PillarOrientation>()
                .name("pillar-axis-" + row + "-" + col)
                .description("Log/Pillar axis orientation for " + label)
                .defaultValue(PillarOrientation.VERTICAL)
                .visible(() -> false)
                .build()
            );
        }
    }

    private boolean isSlabSelected(BlockListSetting setting) {
        List<Block> blocks = setting.get();
        return blocks != null && !blocks.isEmpty() && blocks.get(0) instanceof SlabBlock;
    }

    private boolean isStairSelected(BlockListSetting setting) {
        List<Block> blocks = setting.get();
        return blocks != null && !blocks.isEmpty() && blocks.get(0) instanceof StairsBlock;
    }

    private boolean isTrapdoorSelected(BlockListSetting setting) {
        List<Block> blocks = setting.get();
        return blocks != null && !blocks.isEmpty() && blocks.get(0) instanceof TrapdoorBlock;
    }

    private boolean isPillarSelected(BlockListSetting setting) {
        List<Block> blocks = setting.get();
        return blocks != null && !blocks.isEmpty() && blocks.get(0) instanceof PillarBlock;
    }

    private boolean isHalfBlockSelected(BlockListSetting setting) {
        return isSlabSelected(setting) || isStairSelected(setting) || isTrapdoorSelected(setting);
    }

    private boolean isHorizontalFacingSelected(BlockListSetting setting) {
        return isStairSelected(setting) || isTrapdoorSelected(setting);
    }

    //--- END NEW ROTATION OPTIONS ---\\
    private String getBlockButtonText(BlockListSetting setting, String fallback) {
        List<Block> blocks = setting.get();
        if (blocks == null || blocks.isEmpty()) {
            return fallback;
        }
        return "[+] " + blocks.get(0).getName().getString();
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WVerticalList rootList = theme.verticalList();
        buildUIContents(theme, rootList);
        return rootList;
    }

    private void buildUIContents(GuiTheme theme, WVerticalList rootList) {
        rootList.clear();

        // --- 7x7 Grid Profiles Bar (With individual save state & inner padding, matching Wall Miner) ---
        WSection profileSection = rootList.add(theme.section("Profile Settings", profileSectionExpanded.get())).padTop(6.75).expandX()
            .widget();
        profileSection.action = () -> profileSectionExpanded.set(profileSection.isExpanded());

        WVerticalList profileBody = profileSection.add(theme.verticalList()).expandX().padBottom(7.25).padTop(11).widget(); //<-- INSIDE THE PROFILE SECTION

        WTable profileTable = profileBody.add(theme.table()).expandX().widget();

        // Row 1: Profile Name Box + Save Button
        profileTable.add(theme.label("Name:")).padBottom(5.75); //<-- BETWEEN THE 2 PROFILE SECTION BUTTON ROWS
        WTextBox nameBox = profileTable.add(theme.textBox("", "Profile name...")).expandX().padBottom(5.75).widget();
        WButton saveBtn = profileTable.add(theme.button("Save")).padBottom(5.75).widget();
        profileTable.row();

        // Row 2: Dropdown + Load + Delete Buttons
        profileTable.add(theme.label("Saved:")).padBottom(0); //<-- INSIDE BOTTOM OF PROFILE SECTION (BELOW 2ND BUTTON ROW)
        WHorizontalList dropdownHolder = profileTable.add(theme.horizontalList()).expandX().padBottom(0).widget(); //<-- BELOW THE 2 PROFILE BUTTON ROWS
        WHorizontalList actionBtns = profileTable.add(theme.horizontalList()).padBottom(0).widget();
        WButton loadBtn = actionBtns.add(theme.button("Load")).widget();
        WButton deleteBtn = actionBtns.add(theme.button("Delete")).widget();

        final Runnable[] refreshDropdown = new Runnable[1];
        refreshDropdown[0] = () -> {
            dropdownHolder.clear();
            if (savedProfiles.isEmpty()) {
                selectedProfile = "";
                WDropdown<String> emptyDropdown = dropdownHolder.add(theme.dropdown(new String[]{"None"}, "None")).expandX().widget();
                emptyDropdown.action = () -> {};
            } else {
                String[] names = savedProfiles.keySet().toArray(new String[0]);
                if (!savedProfiles.containsKey(selectedProfile)) selectedProfile = names[0];
                WDropdown<String> dropdown = dropdownHolder.add(theme.dropdown(names, selectedProfile)).expandX().widget();
                dropdown.action = () -> selectedProfile = dropdown.get();
            }
            dropdownHolder.invalidate();
        };
        refreshDropdown[0].run();

        saveBtn.action = () -> {
            String name = nameBox.get().trim();
            if (name.isEmpty()) return;

            List<CellPreset> preset = new ArrayList<>(49);
            for (int i = 0; i < 49; i++) {
                preset.add(new CellPreset(
                    matrixSettings[i].get(),
                    new ArrayList<>(gridBlocks[i].get()),
                    topHalfSettings[i].get(),
                    facingSettings[i].get(),
                    trapdoorOpenSettings[i].get(),
                    pillarAxisSettings[i].get()
                ));
            }
            savedProfiles.put(name, preset);
            selectedProfile = name;
            nameBox.set("");
            refreshDropdown[0].run();
            info("Saved profile '" + name + "'.");
        };

        loadBtn.action = () -> {
            if (selectedProfile.isEmpty() || !savedProfiles.containsKey(selectedProfile)) return;

            List<CellPreset> preset = savedProfiles.get(selectedProfile);
            for (int i = 0; i < Math.min(49, preset.size()); i++) {
                CellPreset cell = preset.get(i);
                matrixSettings[i].set(cell.enabled());
                gridBlocks[i].set(new ArrayList<>(cell.blocks()));
                topHalfSettings[i].set(cell.topHalf());
                facingSettings[i].set(cell.facing());
                trapdoorOpenSettings[i].set(cell.trapdoorOpen());
                pillarAxisSettings[i].set(cell.pillarAxis());
            }
            buildUIContents(theme, rootList);
            rootList.invalidate();
            info("Loaded profile '" + selectedProfile + "'.");
        };

        deleteBtn.action = () -> {
            if (selectedProfile.isEmpty() || !savedProfiles.containsKey(selectedProfile)) return;

            String removed = selectedProfile;
            savedProfiles.remove(removed);
            refreshDropdown[0].run();
            info("Deleted profile '" + removed + "'.");
        };

        rootList.add(theme.horizontalSeparator()).expandX().padBottom(12).padTop(6.75);  //<-- BELOW PROFILES SECTION
        rootList.add(theme.label("--- 7x7 Toggle Grid Layout ---"));
        rootList.add(theme.horizontalSeparator()).expandX().padVertical(12);  //<-- ABOVE GRID PATTERN TOGGLES

        WTable table = rootList.add(theme.table()).widget();
        for (int i = 0; i < 49; i++) {
            final int index = i;
            uiCheckboxCache[index] = table.add(theme.checkbox(matrixSettings[index].get())).widget();
            uiCheckboxCache[index].action = () -> matrixSettings[index].set(uiCheckboxCache[index].checked);
            if ((i + 1) % 7 == 0) {
                table.row();
            }
        }

        rootList.add(theme.horizontalSeparator()).expandX().padTop(12).padBottom(6.75); //<-- ABOVE LEGEND 2 SECTION

        // --- LEGEND 1 (With individual save state & inner padding) ---
        WSection legend1 = rootList.add(theme.section("Legend 1", legend1Expanded.get())).expandX().widget();
        legend1.action = () -> legend1Expanded.set(legend1.isExpanded());

        WVerticalList legend1Body = legend1.add(theme.verticalList()).expandX().padBottom(4).padTop(12).widget(); //<-- INSIDE THE SECTION
        legend1Body.add(theme.label("Stairs/Trapdoors:   [F] , [K] , [L] , [R]"));
        legend1Body.add(theme.label("Slabs/ Trapdoors:   [B] , [T]"));
        legend1Body.add(theme.label("            Trapdoors:    [O] , [C]"));
        legend1Body.add(theme.label("           Logs/Pillars:   [Y] , [F] , [S]"));
        legend1Body.add(theme.label(""));
        legend1Body.add(theme.label("(Y= Axis ~up,down~  ,  S= Side)"));
        legend1Body.add(theme.label("(F= Forward  ,  K= Backward)"));
        legend1Body.add(theme.label("(B= Bottom  ,  T= Top)"));
        legend1Body.add(theme.label("(L= Left  ,  R= Right)"));
        legend1Body.add(theme.label("(O= Open  ,  C= Closed)"));

        rootList.add(theme.horizontalSeparator()).expandX().padVertical(5.5); //<-- BETWEEN LEGEND 1 & SECTIONS

        // --- LEGEND 2 (With individual save state & inner padding) ---
        WSection legend2 = rootList.add(theme.section("Legend 2", legend2Expanded.get())).expandX().widget();
        legend2.action = () -> legend2Expanded.set(legend2.isExpanded());

        WVerticalList legend2Body = legend2.add(theme.verticalList()).expandX().padBottom(6).padTop(11).widget(); //<-- INSIDE THE SECTION
        legend2Body.add(theme.label("   Half:    [B] , [T]   |   Face: [F] , [K] , [L] , [R]"));
        legend2Body.add(theme.label("Trapdoor: [O] , [C]   |   Logs: [Y] , [F] , [S]"));

        rootList.add(theme.horizontalSeparator()).expandX().padBottom(12.5).padTop(6.75);  //<-- BELOW THE LEGEND 2 SECTION
        rootList.add(theme.label("--- 7x7 Block Grid Selections ---"));
        rootList.add(theme.horizontalSeparator()).expandX().padTop(12).padBottom(7.75); //<-- ABOVE THE MASTER SECTION

        // --- MASTER SECTION (Moved between dividers with inner padding & aligned rows) ---
        WSection masterSection = rootList.add(theme.section("Master Section", masterExpanded.get())).expandX().widget();
        masterSection.action = () -> masterExpanded.set(masterSection.isExpanded());

        WVerticalList masterBody = masterSection.add(theme.verticalList()).expandX().padBottom(5.75).padTop(12.5).widget(); //<--- INSIDE THE MASTER SECTION TOP/BOTTOM

        // Row 1: Master Override Label + Select Button + Rotation Options + Reset
        WHorizontalList masterRow = masterBody.add(theme.horizontalList()).expandX().padBottom(7.5).widget(); //<-- BETWEEN THE 1ST & 2ND BUTTON ROWS
        masterRow.add(theme.label("Master Override: "));

        WButton masterBtn = masterRow.add(theme.button(getBlockButtonText(this.masterOverride, "Select Override"))).widget();
        masterBtn.action = () -> {
            MinecraftClient.getInstance().setScreen(
                new BlockListSettingScreen(theme, this.masterOverride) {
                    @Override
                    public void close() {
                        super.close();
                        buildUIContents(theme, rootList);
                        rootList.invalidate();
                    }
                }
            );
        };

        if (isHalfBlockSelected(this.masterOverride)) {
            WButton masterHalfBtn = masterRow.add(theme.button(masterTopHalf.get() ? "Half: Top" : "Half: Bottom")).widget();
            masterHalfBtn.action = () -> {
                masterTopHalf.set(!masterTopHalf.get());
                masterHalfBtn.set(masterTopHalf.get() ? "Half: Top" : "Half: Bottom");
            };
        }

        if (isHorizontalFacingSelected(this.masterOverride)) {
            WButton masterFacingBtn = masterRow.add(theme.button("Face: " + masterFacing.get().fullLabel)).widget();
            masterFacingBtn.action = () -> {
                RelativeFacing next = masterFacing.get().next();
                masterFacing.set(next);
                masterFacingBtn.set("Face: " + next.fullLabel);
            };
        }

        if (isTrapdoorSelected(this.masterOverride)) {
            WButton masterOpenBtn = masterRow.add(theme.button(masterTrapdoorOpen.get() ? "State: Open" : "State: Closed")).widget();
            masterOpenBtn.action = () -> {
                masterTrapdoorOpen.set(!masterTrapdoorOpen.get());
                masterOpenBtn.set(masterTrapdoorOpen.get() ? "State: Open" : "State: Closed");
            };
        }

        if (isPillarSelected(this.masterOverride)) {
            WButton masterAxisBtn = masterRow.add(theme.button("Axis: " + masterPillarAxis.get().fullLabel)).widget();
            masterAxisBtn.action = () -> {
                PillarOrientation next = masterPillarAxis.get().next();
                masterPillarAxis.set(next);
                masterAxisBtn.set("Axis: " + next.fullLabel);
            };
        }
        WButton masterReset = masterRow.add(theme.button("Reset")).widget();
        masterReset.action = () -> {
            this.masterOverride.reset();
            this.masterTopHalf.reset();
            this.masterFacing.reset();
            this.masterTrapdoorOpen.reset();
            this.masterPillarAxis.reset();
            buildUIContents(theme, rootList);
            rootList.invalidate();
        };

// Row 2: Grid & Block Reset Buttons (Moved under Master Override row)
        WHorizontalList buttonRow = masterBody.add(theme.horizontalList()).expandX().widget();
        WButton resetBtn = buttonRow.add(theme.button("Reset (All True)")).widget();
        resetBtn.action = () -> updateAllCheckboxes(true);
        WButton clearBtn = buttonRow.add(theme.button("Clear (All False)")).widget();
        clearBtn.action = () -> updateAllCheckboxes(false);
        WButton resetBlocksBtn = buttonRow.add(theme.button("Reset All Blocks")).widget();
        resetBlocksBtn.action = () -> {
            for (int i = 0; i < 49; i++) {
                if (this.gridBlocks[i] != null) this.gridBlocks[i].reset();
                if (this.topHalfSettings[i] != null) this.topHalfSettings[i].reset();
                if (this.facingSettings[i] != null) this.facingSettings[i].reset();
                if (this.trapdoorOpenSettings[i] != null) this.trapdoorOpenSettings[i].reset();
                if (this.pillarAxisSettings[i] != null) this.pillarAxisSettings[i].reset();
            }
            buildUIContents(theme, rootList);
            rootList.invalidate();
        };

        rootList.add(theme.horizontalSeparator()).expandX().padTop(8.5).padBottom(17); //<-- UNDER THE MASTER SECTION

// --- 7x7 Block Grid Selections Table --- \\
        WTable blockGridTable = rootList.add(theme.table()).widget();
        for (int i = 0; i < 49; i++) {
            final int index = i;
            WHorizontalList cellList = blockGridTable.add(theme.horizontalList()).widget();
            WButton selectBlockBtn = cellList.add(theme.button(getBlockButtonText(this.gridBlocks[index], "Select"))).widget();
            selectBlockBtn.action = () -> {
                MinecraftClient.getInstance().setScreen(
                    new BlockListSettingScreen(theme, this.gridBlocks[index]) {
                        @Override
                        public void close() {
                            super.close();
                            buildUIContents(theme, rootList);
                            rootList.invalidate();
                        }
                    }
                );
            };

            if (isHalfBlockSelected(this.gridBlocks[index])) {
                WButton halfToggleBtn = cellList.add(theme.button(topHalfSettings[index].get() ? "[T]" : "[B]")).widget();
                halfToggleBtn.action = () -> {
                    boolean newState = !topHalfSettings[index].get();
                    topHalfSettings[index].set(newState);
                    halfToggleBtn.set(newState ? "[T]" : "[B]");
                };
            }

            if (isHorizontalFacingSelected(this.gridBlocks[index])) {
                WButton facingToggleBtn = cellList.add(theme.button(facingSettings[index].get().shortLabel)).widget();
                facingToggleBtn.action = () -> {
                    RelativeFacing next = facingSettings[index].get().next();
                    facingSettings[index].set(next);
                    facingToggleBtn.set(next.shortLabel);
                };
            }

            if (isTrapdoorSelected(this.gridBlocks[index])) {
                WButton openToggleBtn = cellList.add(theme.button(trapdoorOpenSettings[index].get() ? "[O]" : "[C]")).widget();
                openToggleBtn.action = () -> {
                    boolean newState = !trapdoorOpenSettings[index].get();
                    trapdoorOpenSettings[index].set(newState);
                    openToggleBtn.set(newState ? "[O]" : "[C]");
                };
            }

            if (isPillarSelected(this.gridBlocks[index])) {
                WButton axisToggleBtn = cellList.add(theme.button(pillarAxisSettings[index].get().shortLabel)).widget();
                axisToggleBtn.action = () -> {
                    PillarOrientation next = pillarAxisSettings[index].get().next();
                    pillarAxisSettings[index].set(next);
                    axisToggleBtn.set(next.shortLabel);
                };
            }

            if ((i + 1) % 7 == 0) {
                blockGridTable.row();
            }
        }
// Solid horizontal separator line between the two sections GRID SELECTION & BIND (no "" inside!)
        rootList.add(theme.horizontalSeparator()).expandX().padTop(15).padBottom(7);
    }

    //--- End 7x7 Grid Block Placement Layout  ---\\
    private void updateAllCheckboxes(boolean state) {
        for (int i = 0; i < 49; i++) {
            matrixSettings[i].set(state);
            if (uiCheckboxCache[i] != null) {
                uiCheckboxCache[i].checked = state;
            }
        }
    }

    //--- NEW ON ACTIVATE TO FIX ROW1 MISPLACEMENT--\\
    private BlockPos lastPlacedPos = null;
    private Direction lockedDir = null;
    private final Map<BlockPos, Integer> pendingTrapdoorFlips = new HashMap<>();

    //--- END NEW ON ACTIVATE TO FIX ROW1 MISPLACEMENT--\\
    @Override
    public void onActivate() {
        this.pendingTrapdoorFlips.clear();
//        this.blocksSkipped = 0;  //--- placement delay skips 1st placement and places at selected counter instead
        this.blocksSkipped = this.spacing.get();  //--- new setting starts placement right away
        if (this.mc.player != null) {
            this.lastPlacedPos = this.mc.player.getBlockPos();
            this.lockedDir = this.mc.player.getHorizontalFacing();
        }
    }
//--- END NEW ON ACTIVATE TO FIX ROW1 MISPLACEMENT--\\

    //--- NEW ON PRE-TICK TO FIX ROW1 MISPLACEMENT--\\
    @EventHandler
    private void onTickPre(TickEvent.Pre event) {
        if (this.mc.options == null) return;
        if (this.walkForward.get()) {
            this.mc.options.forwardKey.setPressed(true);
        }
    }
//--- END NEW ON PRE-TICK TO FIX ROW1 MISPLACEMENT--\\

    //--- NEW ON DEACTIVATE TO FIX ROW1 MISPLACEMENT--\\
    @Override
    public void onDeactivate() {
        if (this.mc.options != null && this.mc.options.forwardKey != null) {
            this.mc.options.forwardKey.setPressed(false);
        }
        this.lastPlacedPos = null;
        this.lockedDir = null;
        this.pendingTrapdoorFlips.clear();
    }
//--- END NEW ON DEACTIVATE TO FIX ROW1 MISPLACEMENT--\\

    //--- NEW ON TICK TO FIX ROW1 MISPLACEMENT--\\
    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (this.mc.player == null || this.mc.world == null || this.mc.interactionManager == null) return;

//--- Always process queued trapdoor flips even if the player slows down or pauses ---\\
        this.processPendingTrapdoorFlips();
        if (this.mc.player.input.movementForward <= 0.0F) return;
        if (this.lockedDir == null || this.lastPlacedPos == null) {
            this.lockedDir = this.mc.player.getHorizontalFacing();
            this.lastPlacedPos = this.mc.player.getBlockPos();
            return;
        }

        BlockPos currentPos = this.mc.player.getBlockPos();
        if (currentPos.equals(this.lastPlacedPos)) return;

        //--- FIX FOR C4-R6 & R7 NOT PLACED---\\
        // Wait until the player's 0.3-radius hitbox has completely cleared lastPlacedPos
        Vec3d lastCenter = Vec3d.ofBottomCenter(this.lastPlacedPos);
        double dx = Math.abs(this.mc.player.getX() - lastCenter.x);
        double dz = Math.abs(this.mc.player.getZ() - lastCenter.z);
        if (dx < 0.85 && dz < 0.85) return; // 0.5 (block half-width) + 0.3 (player half-width) + 0.05 buffer
        //--- END FIX FOR C4-R6 & R7 NOT PLACED---\\

//--- NEW PLACEMENT DELAY TOGGLE/SLIDER ---\\
// --- ADD DELAY CHECK HERE ---
        if (this.useSpacing.get()) {
            if (this.blocksSkipped < this.spacing.get()) {
                this.blocksSkipped++;
                this.lastPlacedPos = currentPos; // Move the anchor forward without placing
                return;
            }
            this.blocksSkipped = 0;
        }
//--- END PLACEMENT DELAY TOGGLE/SLIDER ---\\

        Direction rightDir = this.lockedDir.rotateYClockwise();
        BlockPos basePos = this.lastPlacedPos;
        this.lastPlacedPos = currentPos;

// Pass 1: Standard full blocks
        this.placeGridPass(basePos, this.lockedDir, rightDir, 1);

// Pass 2: Pillars/Logs (so stairs/trapdoors have solid side blocks to click against on Row 1)
        this.placeGridPass(basePos, this.lockedDir, rightDir, 2);

// Pass 3: Stairs, Slabs, and Trapdoors
        this.placeGridPass(basePos, this.lockedDir, rightDir, 3);
    }
    //--- END NEW ON TICK TO FIX ROW1 MISPLACEMENT--\\

    //--- PROCESS QUEUED TRAPDOOR FLIPS FOR FOLIA/GRIMAC RELIABILITY ---\\
    private void processPendingTrapdoorFlips() {
        if (this.pendingTrapdoorFlips.isEmpty()) return;
        int flipsThisTick = 0;
        double maxReachSq = 7.0 * 7.0; // Matches 7-block reach limit
        Vec3d eyePos = this.mc.player.getEyePos();
        Iterator<Map.Entry<BlockPos, Integer>> iterator = this.pendingTrapdoorFlips.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Integer> entry = iterator.next();
            BlockPos pos = entry.getKey();
            int ticksLeft = entry.getValue();
            if (ticksLeft <= 0) {
                iterator.remove();
                continue;
            }

//--- Drop if player walked/flew out of reach ---\\
            if (eyePos.squaredDistanceTo(Vec3d.ofCenter(pos)) > maxReachSq) {
                iterator.remove();
                continue;
            }

            BlockState state = this.mc.world.getBlockState(pos);
            if (state.getBlock() instanceof TrapdoorBlock) {

//--- Already open -> done ---\\
                if (state.get(TrapdoorBlock.OPEN)) {
                    iterator.remove();
                    continue;
                }

//--- Cap flips per tick to prevent packet burst drops on Folia/GrimAC ---\\
                if (flipsThisTick < 2) {
                    BlockHitResult flipHit = new BlockHitResult(
                        Vec3d.ofCenter(pos),
                        Direction.UP,
                        pos,
                        false
                    );

                    this.mc.interactionManager.interactBlock(this.mc.player, Hand.MAIN_HAND, flipHit);
                    this.mc.player.swingHand(Hand.MAIN_HAND);

//--- Predict state locally so we don't double-toggle it closed on high-ping ticks ---\\
                    this.mc.world.setBlockState(pos, state.with(TrapdoorBlock.OPEN, true));
                    iterator.remove();
                    flipsThisTick++;
                    continue;
                }
            }
//--- Wait up to 15 ticks for Folia region thread confirmation ---\\
            entry.setValue(ticksLeft - 1);
        }
    }
    //--- END PROCESS QUEUED TRAPDOOR FLIPS ---\

    //--- NEW GRIDPASS TO FIX ROW1 MISPLACEMENT--\
    private void placeGridPass(BlockPos basePos, Direction playerDir, Direction rightDir, int pass) {
        for (int guiRow = 6; guiRow >= 0; --guiRow) {
            for (int colIdx = 0; colIdx < 7; ++colIdx) {
                int i = guiRow * 7 + colIdx;

                if (!this.matrixSettings[i].get()) continue;
                Block targetedBlock = null;
                boolean placeTopHalf = false;
                RelativeFacing stairFacing = RelativeFacing.FRONT;
                boolean openTrapdoor = false;
                PillarOrientation pillarAxis = PillarOrientation.VERTICAL;
                List masterSelection = this.masterOverride.get();

                if (masterSelection != null && !masterSelection.isEmpty()) {
                    targetedBlock = (Block) masterSelection.get(0);
                    placeTopHalf = this.masterTopHalf.get();
                    stairFacing = this.masterFacing.get();
                    openTrapdoor = this.masterTrapdoorOpen.get();
                    pillarAxis = this.masterPillarAxis.get();
                } else {
                    List cellSelection = this.gridBlocks[i].get();
                    if (cellSelection != null && !cellSelection.isEmpty()) {
                        targetedBlock = (Block) cellSelection.get(0);
                        placeTopHalf = this.topHalfSettings[i].get();
                        stairFacing = this.facingSettings[i].get();
                        openTrapdoor = this.trapdoorOpenSettings[i].get();
                        pillarAxis = this.pillarAxisSettings[i].get();
                    }
                }

                if (targetedBlock == null || targetedBlock == Blocks.AIR) continue;

//--- THIS IS WHERE isHalfBlock & isPillar GO ---\\
                boolean isHalfBlock = targetedBlock instanceof SlabBlock || targetedBlock instanceof StairsBlock || targetedBlock instanceof TrapdoorBlock;
                boolean isPillar = targetedBlock instanceof PillarBlock;
                int blockPass = isHalfBlock ? 3 : (isPillar ? 2 : 1);
                if (pass != blockPass) continue;
// ---------------------------------------------- \\

                int rowOffset = 6 - guiRow;
                int lateralOffset = colIdx - 3;
                BlockPos targetPos = basePos.up(rowOffset).offset(rightDir, lateralOffset);
                if (!this.mc.world.getBlockState(targetPos).isReplaceable()) continue;
                final Block finalTargetBlock = targetedBlock;
                FindItemResult itemResult = InvUtils.findInHotbar(itemStack ->
                    itemStack.getItem() instanceof BlockItem && ((BlockItem) itemStack.getItem()).getBlock() == finalTargetBlock
                );

                if (itemResult.isHotbar()) {
                    boolean isStair = targetedBlock instanceof StairsBlock;
                    boolean isTrapdoor = targetedBlock instanceof TrapdoorBlock;
                    boolean needsYawSpoof = isStair || isTrapdoor || isPillar;
                    BlockHitResult hitResult = this.createPlacementHitResult(
                        targetPos, playerDir, rightDir, isHalfBlock, placeTopHalf, isPillar, pillarAxis
                    );

                    float targetYaw = this.mc.player.getYaw();
                    float targetPitch = this.mc.player.getPitch();

                    if (isPillar) {
                        if (pillarAxis == PillarOrientation.VERTICAL) {
                            targetPitch = 90f;
                        } else if (pillarAxis == PillarOrientation.FORWARD) {
                            targetYaw = this.directionToYaw(playerDir);
                            targetPitch = 0f;
                        } else {
                            targetYaw = this.directionToYaw(rightDir);
                            targetPitch = 0f;
                        }
                    } else if (needsYawSpoof) {
                        Direction targetFacingDir = this.resolveWorldDirection(playerDir, stairFacing);

//--- Trapdoors face opposite of player look direction when placed ---\\
                        if (isTrapdoor) {
                            targetFacingDir = targetFacingDir.getOpposite();
                        }

                        targetYaw = this.directionToYaw(targetFacingDir);
                    }

                    final int slot = itemResult.slot();
                    final boolean queueTrapdoor = isTrapdoor && openTrapdoor && targetedBlock != Blocks.IRON_TRAPDOOR;
                    final BlockPos trapdoorPos = targetPos.toImmutable();

                    Runnable placeAction = () -> {
                        int prevSlot = this.mc.player.getInventory().selectedSlot;
                        InvUtils.swap(slot, false);

                        this.mc.interactionManager.interactBlock(this.mc.player, Hand.MAIN_HAND, hitResult);
                        this.mc.player.swingHand(Hand.MAIN_HAND);

                        InvUtils.swap(prevSlot, false);

//--- Queue trapdoor to flip open (vertical) once Folia confirms placement ---\\
                        if (queueTrapdoor) {
                            this.pendingTrapdoorFlips.put(trapdoorPos, 15);
                        }
                    };

                    if (needsYawSpoof) {
                        Rotations.rotate(targetYaw, targetPitch, 50, placeAction);
                    } else {
                        placeAction.run();
                    }
                }
            }
        }
    }
//--- END NEW GRIDPASS TO FIX ROW1 MISPLACEMENTS ---\

    private Direction resolveWorldDirection(Direction playerDir, RelativeFacing rel) {
        return switch (rel) {
            case FRONT -> playerDir;
            case BACK -> playerDir.getOpposite();
            case LEFT -> playerDir.rotateYCounterclockwise();
            case RIGHT -> playerDir.rotateYClockwise();
        };
    }
    private float directionToYaw(Direction dir) {
        return switch (dir) {
            case SOUTH -> 0.0f;
            case WEST -> 90.0f;
            case NORTH -> 180.0f;
            case EAST -> -90.0f;
            default -> 0.0f;
        };
    }

    private BlockHitResult createPlacementHitResult(
        BlockPos targetPos,
        Direction playerDir,
        Direction rightDir,
        boolean isHalfBlock,
        boolean topHalf,
        boolean isPillar,
        PillarOrientation pillarAxis
    ) {

        if (isPillar) {
//--- Select neighbor faces aligned with the chosen X/Y/Z axis ---\\
            // Minecraft determines AXIS strictly from the BlockHitResult's hitFace axis.
            Direction desiredHitFace = switch (pillarAxis) {
                case VERTICAL -> Direction.UP;
                case FORWARD -> playerDir;
                case SIDEWAYS -> rightDir;
            };

            BlockPos supportPos = targetPos.offset(desiredHitFace.getOpposite());
            boolean hasSupport = !mc.world.getBlockState(supportPos).isReplaceable();

            BlockPos clickTarget = hasSupport ? supportPos : targetPos;
            Vec3d hitVec = Vec3d.ofCenter(clickTarget).add(
                desiredHitFace.getOffsetX() * 0.5,
                desiredHitFace.getOffsetY() * 0.5,
                desiredHitFace.getOffsetZ() * 0.5
            );
            return new BlockHitResult(hitVec, desiredHitFace, clickTarget, false);
        }

        BlockPos neighborPos = targetPos;
        Direction side = Direction.UP;
        Direction[] horizontalDirs = { playerDir, rightDir, rightDir.getOpposite(), playerDir.getOpposite() };
        boolean foundNeighbor = false;

        if (isHalfBlock) {

//--- 1. Prefer horizontal neighbors so Y-offset (0.75 vs 0.25) controls top/bottom placement ---\\
            for (Direction dir : horizontalDirs) {
                if (!mc.world.getBlockState(targetPos.offset(dir)).isReplaceable()) {
                    neighborPos = targetPos.offset(dir);
                    side = dir.getOpposite();
                    foundNeighbor = true;
                    break;
                }
            }

//--- 2. Fallback to vertical neighbors matching the desired half ---\\
            if (!foundNeighbor) {
                if (topHalf && !mc.world.getBlockState(targetPos.up()).isReplaceable()) {
                    neighborPos = targetPos.up();
                    side = Direction.DOWN;
                    foundNeighbor = true;
                } else if (!topHalf && !mc.world.getBlockState(targetPos.down()).isReplaceable()) {
                    neighborPos = targetPos.down();
                    side = Direction.UP;
                    foundNeighbor = true;
                }
            }
        }

//--- Default neighbor search for standard full blocks or fallback ---\\
        if (!foundNeighbor) {
            if (!mc.world.getBlockState(targetPos.down()).isReplaceable()) {
                neighborPos = targetPos.down();
                side = Direction.UP;
            } else {
                for (Direction dir : horizontalDirs) {
                    if (!mc.world.getBlockState(targetPos.offset(dir)).isReplaceable()) {
                        neighborPos = targetPos.offset(dir);
                        side = dir.getOpposite();
                        break;
                    }
                }
            }
        }

        double hitX = neighborPos.getX() + 0.5 + (side.getOffsetX() * 0.5);
        double hitY = neighborPos.getY() + 0.5 + (side.getOffsetY() * 0.5);
        double hitZ = neighborPos.getZ() + 0.5 + (side.getOffsetZ() * 0.5);
        if (isHalfBlock) {
            if (side == Direction.DOWN) {
                hitY = targetPos.getY() + 1.0;
            } else if (side == Direction.UP) {
                hitY = targetPos.getY();
            } else {
                hitY = targetPos.getY() + (topHalf ? 0.75 : 0.25);
            }
        }
        return new BlockHitResult(new Vec3d(hitX, hitY, hitZ), side, neighborPos, false);
    }

    //--- NEW SAVE FEATURE ---\\
    @Override
    public NbtCompound toTag() {
        NbtCompound tag = super.toTag();
        tag.putBoolean("bindSectionExpanded", bindSectionExpanded);
        tag.putString("selectedProfile", selectedProfile);

        NbtCompound profilesTag = new NbtCompound();
        for (Map.Entry<String, List<CellPreset>> entry : savedProfiles.entrySet()) {
            NbtList cellsList = new NbtList();
            for (CellPreset cell : entry.getValue()) {
                NbtCompound cTag = new NbtCompound();
                cTag.putBoolean("enabled", cell.enabled());
                cTag.putBoolean("topHalf", cell.topHalf());
                cTag.putString("facing", cell.facing().name());
                cTag.putBoolean("trapdoorOpen", cell.trapdoorOpen());
                cTag.putString("pillarAxis", cell.pillarAxis().name());

                NbtList bList = new NbtList();
                for (Block b : cell.blocks()) {
                    bList.add(NbtString.of(Registries.BLOCK.getId(b).toString()));
                }
                cTag.put("blocks", bList);
                cellsList.add(cTag);
            }
            profilesTag.put(entry.getKey(), cellsList);
        }
        tag.put("savedProfiles", profilesTag);
        return tag;
    }

    @Override
    public Module fromTag(NbtCompound tag) {
        super.fromTag(tag);
        if (tag.contains("bindSectionExpanded")) bindSectionExpanded = tag.getBoolean("bindSectionExpanded");
        if (tag.contains("selectedProfile")) selectedProfile = tag.getString("selectedProfile");

        savedProfiles.clear();
        if (tag.contains("savedProfiles")) {
            NbtCompound profilesTag = tag.getCompound("savedProfiles");
            for (String key : profilesTag.getKeys()) {
                NbtList cellsList = profilesTag.getList(key, NbtElement.COMPOUND_TYPE);
                List<CellPreset> preset = new ArrayList<>(49);
                for (int i = 0; i < cellsList.size(); i++) {
                    NbtCompound cTag = cellsList.getCompound(i);
                    boolean enabled = cTag.getBoolean("enabled");
                    boolean topHalf = cTag.getBoolean("topHalf");
                    RelativeFacing facing = cTag.contains("facing") ? RelativeFacing.valueOf(cTag.getString("facing")) : RelativeFacing.FRONT;
                    boolean trapdoorOpen = cTag.getBoolean("trapdoorOpen");
                    PillarOrientation pillarAxis = cTag.contains("pillarAxis") ? PillarOrientation.valueOf(cTag.getString("pillarAxis")) : PillarOrientation.VERTICAL;

                    List<Block> blocks = new ArrayList<>();
                    NbtList bList = cTag.getList("blocks", NbtElement.STRING_TYPE);
                    for (int j = 0; j < bList.size(); j++) {
                        Identifier id = Identifier.tryParse(bList.getString(j));
                        if (id != null && Registries.BLOCK.containsId(id)) {
                            blocks.add(Registries.BLOCK.get(id));
                        }
                    }
                    preset.add(new CellPreset(enabled, blocks, topHalf, facing, trapdoorOpen, pillarAxis));
                }
                savedProfiles.put(key, preset);
            }
        }
        return this;
    }
}
//--- END NEW SAVE FEATURE ---\\
//--- END NEW UPDATED WITH ROTATION OPTIONS ---\\
