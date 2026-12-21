package com.chum.addon.modules;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.screens.settings.BlockSettingScreen;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;

//--- NEW SAVE/LOAD EXPANDED STATE ---\\
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Identifier;
//--- end NEW SAVE/LOAD EXPANDED STATE ---\\

import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class FloorMaster extends Module {

    //--- NEW SAVE/LOAD EXPANDED STATE ---\\
    private boolean masterSectionExpanded = false; // ?? = ?? , ?? = ??
    private boolean slotsSectionExpanded = true; // true = open by default, false = closed by default
    public boolean bindSectionExpanded = false; // false = closed by default, true = open by default
    public boolean legendSectionExpanded = true; // true = open by default, false = closed by default
    //--- END NEW SAVE/LOAD EXPANDED STATE ---\\

    public enum Mode {Place, Replace}

    public enum FaceDir {F, K, L, R}       // Forward, Backward, Left, Right

    public enum HalfMode {B, T}          // Bottom, Top

    public enum OpenMode {C, O}          // Closed, Open

    public enum AxisMode {Y, F, S}       // Up/Down (Y), Forward (F), Side (S)

    public static class OrientationConfig {
        public FaceDir face = FaceDir.F;
        public HalfMode half = HalfMode.B;
        public OpenMode open = OpenMode.C;
        public AxisMode axis = AxisMode.Y;

        public void reset() {
            face = FaceDir.F;
            half = HalfMode.B;
            open = OpenMode.C;
            axis = AxisMode.Y;
        }

        //--- NEW SAVE/LOAD CURRENT BLOCK SELECTIONS ---\\
        public NbtCompound toTag() {
            NbtCompound tag = new NbtCompound();
            tag.putString("face", face.name());
            tag.putString("half", half.name());
            tag.putString("open", open.name());
            tag.putString("axis", axis.name());
            return tag;
        }

        public void fromTag(NbtCompound tag) {
            if (tag.contains("face")) face = FaceDir.valueOf(tag.getString("face"));
            if (tag.contains("half")) half = HalfMode.valueOf(tag.getString("half"));
            if (tag.contains("open")) open = OpenMode.valueOf(tag.getString("open"));
            if (tag.contains("axis")) axis = AxisMode.valueOf(tag.getString("axis"));
        }
        //--- END NEW SAVE/LOAD CURRENT BLOCK SELECTIONS ---\\
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgHidden = settings.createGroup("Master Settings (Hidden)"); //<-?(Hidden)

    //--- NEW SAVE/LOAD CURRENT BLOCK SELECTIONS ---\\
    private record SlotPreset(Block block, NbtCompound orientTag) {
    }

    private final Map<String, List<SlotPreset>> savedProfiles = new LinkedHashMap<>();
    private String selectedProfile = "";
    //--- NEW SAVE/LOAD CURRENT BLOCK SELECTIONS ---\\

    private Runnable rebuildLaneUI;

    //-------- ADDING A MODE TOGGLE BIND ------\\
    // Line 152: Remove sgGeneral.add(...) here
    private final Setting<Mode> mode = new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Place in open air or replace existing blocks with the selected block.")
        .defaultValue(Mode.Place)
        //.visible(() -> false)  //<-- REPLACE IS BUGGED <-----
        .build();

    // Line 165: Add the bind first
    private final Setting<Keybind> modeToggleBind = sgGeneral.add(new KeybindSetting.Builder()
        .name("mode-toggle-bind")
        .description("Keybind to toggle between Place & Replace.")
        .defaultValue(Keybind.none())
        .action(() -> {
            Mode nextMode = (mode.get() == Mode.Place) ? Mode.Replace : Mode.Place;
            mode.set(nextMode);
            info("Mode switched to " + nextMode.name() + ".");
        })
        //.visible(() -> false)  //<-- REPLACE IS BUGGED <-----
        .build()
    );

    {
        sgGeneral.add(mode);
    }
//-------- END ADDING A MODE TOGGLE BIND ------\\

    private final Setting<Integer> width = sgGeneral.add(new IntSetting.Builder()
        .name("width")
        .description("1 = center only, up to 5 = center plus 2 blocks to each side.")
        .defaultValue(3)
        .min(1)
        .max(5)
        .sliderRange(1, 5)
        .build()
    );

    private final Setting<Integer> lookahead = sgGeneral.add(new IntSetting.Builder()
        .name("lookahead")
        .description("How many blocks ahead of your position to check and build.")
        .defaultValue(2)
        .min(1)
        .max(7)
        .sliderRange(1, 7)  //<-- changed 1,5 to 1,7
        .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(new BoolSetting.Builder()
        .name("rotate")
        .description("Rotate toward target blocks when placing or breaking.")
        .defaultValue(false)
        .build()
    );

    //--- ADD A FOOT PLACEMENT BUTTON ---\\
    private final Setting<Boolean> placeUnderFeet = sgGeneral.add(new BoolSetting.Builder()
        .name("place-under-feet")
        .description("Also place the row directly beneath your feet when jumping up.")
        .defaultValue(false)
        .build()
    );
    //--- END FOOT PLACEMENT BUTTON ---\\

    //--- ADD A KEYBIND FOR UNDER FEET PLACEMENT ---\\
    private final Setting<Keybind> placeUnderFeetBind = sgGeneral.add(new KeybindSetting.Builder()
        .name("under-feet-bind")
        .description("Keybind to toggle Place Under Feet on or off.")
        .defaultValue(Keybind.none())
        .action(() -> {
            placeUnderFeet.set(!placeUnderFeet.get());
            info("Place Under Feet " + (placeUnderFeet.get() ? "enabled" : "disabled") + ".");
        })
        .build()
    );
//--- END ADD A KEYBIND FOR UNDER FEET PLACEMENT ---\\

    //--- NEW PLACEMENT DELAY ---\\
    private final Setting<Boolean> useSpacing = sgGeneral.add(new BoolSetting.Builder()
        .name("use-spacing")
        .description("Leaves an empty block gap between placed floor rows.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> spacing = sgGeneral.add(new IntSetting.Builder()
        .name("spacing")
        .description("Number of empty blocks to skip between each floor row.")
        .defaultValue(0)
        .min(0)
        .sliderMax(10)
        .build()
    );

    //-- FIX FOR REPLACE BUG --\\
    private final Setting<Boolean> fastBreak = sgGeneral.add(new BoolSetting.Builder()
        .name("fast-break")
        .description("Instantly mines blocks using start/stop break packets.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> doubleMine = sgGeneral.add(new BoolSetting.Builder()
        .name("double-mine")
        .description("Mines two blocks simultaneously using primary and secondary packet breaking.")
        .defaultValue(false)
        .build()
    );
    // --- Mining State Fields (Reset these in onActivate() and onDeactivate()) ---
    private BlockPos primaryBreakPos = null;
    private float primaryProgress = 0f;

    private BlockPos secondaryBreakPos = null;
    private float secondaryProgress = 0f;
    //-- END FIX FOR REPLACE BUG --\\
//-- COLOR PICKER OPTION --\\
    private final Setting<Boolean> renderTargets = sgGeneral.add(new BoolSetting.Builder()
        .name("render-targets")
        .description("Renders colored outlines and fills on active Double-Mine targets.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> target1Color = sgGeneral.add(new ColorSetting.Builder()
        .name("target-1-color")
        .description("Highlight color for the primary breaking block.")
        .defaultValue(new SettingColor(255, 0, 0, 75))
        .build()
    );

    private final Setting<SettingColor> target2Color = sgGeneral.add(new ColorSetting.Builder()
        .name("target-2-color")
        .description("Highlight color for the secondary breaking block.")
        .defaultValue(new SettingColor(0, 100, 255, 75))
        .build()
    );
//-- END COLOR PICKER OPTION --\\

    private int anchorX = 0;
    private int anchorZ = 0;
    private Direction lockedDir = Direction.NORTH;
    private BlockPos lastPlacedPos = null;
//-- END NEW PLACEMENT DELAY ---\\

    //<------------------ END OF GENERAL SETTINGS ----------------->\\
//<----------------- START OF MASTER SETTINGS (RENAME sgHidden to sgHidden) -------------------->\\
    private final Setting<Block> masterBlock = sgHidden.add(new BlockSetting.Builder()
        .name("master-override")
        .defaultValue(Blocks.AIR)
        .visible(() -> false)
        .onChanged(b -> triggerUIRebuild())
        .build()
    );
//<----------------- END OF MASTER SETTINGS (RENAME sgHidden to sgHidden) -------------------->\\

    //<---------------- START OF LANE BLOCK SETTINGS ------------------------------------->\\
    private final Setting<Block> blockSlot1 = createSlotSetting("slot-1");
    private final Setting<Block> blockSlot2 = createSlotSetting("slot-2");
    private final Setting<Block> blockSlot3 = createSlotSetting("slot-3");
    private final Setting<Block> blockSlot4 = createSlotSetting("slot-4");
    private final Setting<Block> blockSlot5 = createSlotSetting("slot-5");

    //--- NEW SLOT 1-5 ON/OFF TOGGLE ---\\
    private final Setting<Boolean> slotEnabled1 = createSlotToggle("slot-enabled-1");
    private final Setting<Boolean> slotEnabled2 = createSlotToggle("slot-enabled-2");
    private final Setting<Boolean> slotEnabled3 = createSlotToggle("slot-enabled-3");
    private final Setting<Boolean> slotEnabled4 = createSlotToggle("slot-enabled-4");
    private final Setting<Boolean> slotEnabled5 = createSlotToggle("slot-enabled-5");

    @SuppressWarnings("unchecked")
    private final Setting<Boolean>[] slotEnabled = new Setting[]{
        slotEnabled1, slotEnabled2, slotEnabled3, slotEnabled4, slotEnabled5
    };
//--- END NEW SLOT 1-5 ON/OFF TOGGLE ---\\

    private final OrientationConfig masterOrient = new OrientationConfig();
    private final OrientationConfig[] slotOrients = new OrientationConfig[]{
        new OrientationConfig(), new OrientationConfig(), new OrientationConfig(),
        new OrientationConfig(), new OrientationConfig()
    };
//<---------------- END OF LANE BLOCK SETTINGS ------------------------------------->\\

    //--- NEW SLOT 1-5 ON/OFF TOGGLE ---\\
    // Helper method (can go right below createSlotSetting):
    private Setting<Boolean> createSlotToggle(String name) {
        return sgHidden.add(new BoolSetting.Builder()
            .name(name)
            .defaultValue(false)
            .visible(() -> false)
            .build()
        );
    }
//--- END NEW SLOT 1-5 ON/OFF TOGGLE ---\\

    private Setting<Block> createSlotSetting(String name) {
        return sgHidden.add(new BlockSetting.Builder()
            .name(name)
            .defaultValue(Blocks.AIR)
            .visible(() -> false)
            .onChanged(b -> triggerUIRebuild())
            .build()
        );
    }

    private void triggerUIRebuild() {
        if (rebuildLaneUI != null) rebuildLaneUI.run();
    }

    //<---------------- START OF MODULE DESCRIPTION - WITH/ROTATIONS INFO ---------------->\\
    public FloorMaster(Category category) {
        super(category, "FloorMaster",
            "Builds or replaces a 1-5 block wide floor ahead as you walk or jump.\n"
                + "\n"
        );
    }
//<---------------- END OF MODULE DESCRIPTION - WITH/ROTATIONS INFO ------------------------>\\

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WVerticalList root = theme.verticalList();

//<-------------- START OF MASTER SETTINGS EXPANDABLE SECTION ------------------------->\\
        // Section 1: Master Settings

        //--- NEW SAVE/LOAD EXPANDED STATE ---\\
        WSection masterSection = root.add(theme.section("Master Settings", masterSectionExpanded)).expandX().padTop(3.65).widget();  //<-- above the master bar ---- ?? //use-->.padTop(3)
        WVerticalList masterContent = masterSection.add(theme.verticalList()).expandX().padBottom(19).widget(); //<-- INSIDE MASTER SECTION
        masterSection.action = () -> masterSectionExpanded = masterSection.isExpanded();  //<-- above the master bar ---- ?? //use-->.padTop(3)
        //--- END NEW SAVE/LOAD EXPANDED STATE ---\\

// Solid horizontal separator line between the two sections MASTER & LANE (no "" inside!)
        root.add(theme.horizontalSeparator()).expandX().padTop(4.25).padBottom(3.75);

        // Section 2: Individual Slot Selections
        //--- NEW SAVE/LOAD EXPANDED STATE ---\\
        WSection slotsSection = root.add(theme.section("Lane Block Selections", slotsSectionExpanded)).expandX().padVertical(0).widget(); //3
        WVerticalList slotsContent = slotsSection.add(theme.verticalList()).expandX().widget();
        slotsSection.action = () -> slotsSectionExpanded = slotsSection.isExpanded();
        //--- END NEW SAVE/LOAD EXPANDED STATE ---\\

// Solid horizontal separator line between the two LANE & BIND (no "" inside!)
        root.add(theme.horizontalSeparator()).expandX().padBottom(4.75).padTop(3.5);

//<-------------- MASTER SETTINGS EXPANDABLE SECTION ------------------------->\\
        @SuppressWarnings("unchecked")
        Setting<Block>[] slots = new Setting[]{blockSlot1, blockSlot2, blockSlot3, blockSlot4, blockSlot5};

        rebuildLaneUI = () -> {
            masterContent.clear();
            slotsContent.clear();

//--- NEW SAVE/LOAD/DELETE CURRENT BLOCK SELECTIONS ---\\

            // --- Lane Profiles Bar (Moved to top of Master Settings) ---
            WTable profileTable = masterContent.add(theme.table()).expandX().padTop(7.25).widget();  //<--- AROUND TOP BUTTON ROW

            // Row 1: "Name:" Label + Profile Name TextBox + Save Button (aligned above Load)
            profileTable.add(theme.label("Name:"));
            WTextBox nameBox = profileTable.add(theme.textBox("", "")).expandX().widget();
            WButton saveBtn = profileTable.add(theme.button("Save")).widget();
            profileTable.row();

            // Row 2: "Saved:" Label + Dropdown + Load & Delete Buttons
            profileTable.add(theme.label("Saved:"));
            WHorizontalList dropdownHolder = profileTable.add(theme.horizontalList()).expandX().widget();
            WButton loadBtn = profileTable.add(theme.button("Load")).widget();
            WButton deleteBtn = profileTable.add(theme.button("Delete")).widget(); // <-- Square button with text
            deleteBtn.tooltip = "Delete Selected Profile";

            //--- NEW SAVE/LOAD/DELETE CURRENT BLOCK SELECTIONS ---\\
            final Runnable[] refreshDropdown = new Runnable[1];
            refreshDropdown[0] = () -> {
                dropdownHolder.clear();
                if (savedProfiles.isEmpty()) {
                    selectedProfile = "";
                    WDropdown<String> emptyDropdown = dropdownHolder.add(theme.dropdown(new String[]{"None"}, "None")).expandX().widget();
                    emptyDropdown.action = () -> emptyDropdown.set("None");
                } else {
                    String[] names = savedProfiles.keySet().toArray(new String[0]);
                    if (!savedProfiles.containsKey(selectedProfile)) selectedProfile = names[0];
                    WDropdown<String> dropdown = dropdownHolder.add(theme.dropdown(names, selectedProfile)).expandX().widget();
                    dropdown.action = () -> selectedProfile = dropdown.get();
                }
            };
            refreshDropdown[0].run();

            saveBtn.action = () -> {
                String name = nameBox.get().trim();
                if (name.isEmpty()) return;

                List<SlotPreset> preset = new ArrayList<>();
                for (int i = 0; i < 5; i++) {
                    preset.add(new SlotPreset(slots[i].get(), slotOrients[i].toTag()));
                }
                savedProfiles.put(name, preset);
                selectedProfile = name;
                nameBox.set("");
                refreshDropdown[0].run();
                info("Saved profile '" + name + "'.");
            };

            loadBtn.action = () -> {
                if (selectedProfile.isEmpty() || !savedProfiles.containsKey(selectedProfile)) return;

                List<SlotPreset> preset = savedProfiles.get(selectedProfile);
                for (int i = 0; i < Math.min(5, preset.size()); i++) {
                    slots[i].set(preset.get(i).block());
                    slotOrients[i].fromTag(preset.get(i).orientTag().copy());
                }
                triggerUIRebuild();
                info("Loaded profile '" + selectedProfile + "'.");
            };

            deleteBtn.action = () -> {
                if (selectedProfile.isEmpty() || !savedProfiles.containsKey(selectedProfile)) return;

                String removed = selectedProfile;
                savedProfiles.remove(removed);
                refreshDropdown[0].run();
                info("Deleted profile '" + removed + "'.");
            };
            masterContent.add(theme.horizontalSeparator()).expandX().padVertical(7.75);  //--- MASTER SECTION MIDDLE DIVIDER
            //--- END NEW SAVE/LOAD/DELETE CURRENT BLOCK SELECTIONS ---\\

            // --- Master Settings Section ---
            WHorizontalList masterRow = masterContent.add(theme.horizontalList()).expandX().padTop(7.5).padBottom(-4).widget();  //<-- above &/or below the Master Reset button row ---

            masterRow.add(theme.label("Master Override:"));

            Block master = masterBlock.get();
            String masterLabel = (master == Blocks.AIR) ? "None" : "[+] " + master.getName().getString();
            WButton masterBtn = masterRow.add(theme.button(masterLabel)).minWidth(90).widget();
            masterBtn.tooltip = masterLabel;
            masterBtn.action = () -> mc.setScreen(new BlockSettingScreen(theme, (BlockSetting) masterBlock));

            if (master != Blocks.AIR) {
                masterRow.add(theme.item(master.asItem().getDefaultStack()));
                addOrientationButtons(theme, masterRow, master, masterOrient);
            }

            WButton masterReset = masterRow.add(theme.button("Master Reset")).widget();
            masterReset.tooltip = "Reset Master Override";
            masterReset.action = () -> {
                masterBlock.reset();
                masterOrient.reset();
                triggerUIRebuild();
            };

            WButton resetAllBtn = masterRow.add(theme.button("Reset All Slots")).expandCellX().right().widget();
            resetAllBtn.tooltip = "Reset all 5 slot selections & orientations";
            resetAllBtn.action = () -> {

//--- UPDATED WITH ON/OFF TOGGLE ---\\
                resetAllBtn.action = () -> {
                    for (int i = 0; i < 5; i++) {
                        slotEnabled[i].set(false);
                        slotOrients[i].reset();
                    }
                    blockSlot1.reset();
                    blockSlot2.reset();
                    blockSlot3.reset();
                    blockSlot4.reset();
                    blockSlot5.reset();
                    triggerUIRebuild();
                };
            };
//--- END UPDATED WITH ON/OFF TOGGLE ---\\

//<-------------- END MASTER SETTINGS EXPANDABLE SECTION ------------------------->\\

            // --- Lane Blocks Section ---
            slotsContent.add(theme.label("          Slab:     |               Face:              |       Trapdoor:      |    Logs/Pillars:        ")).center().padTop(22).padBottom(5); //<-- above &/or below the info //use-->.padTop(22).padBottom(25)5)
            slotsContent.add(theme.label("[B] , [T]   |       [F] , [K] , [L] , [R]       |         [O] , [C]        |      [Y] , [F] , [S]")).center().padBottom(25); //<-- above &/or below the info //use-->.padBottom(25)

            // Empty vertical separator (adjust pad to V,T,B to 6, 8, or 12 for more/less space)
            slotsContent.add(theme.horizontalSeparator()).expandX().padBottom(0); //<-- above &/or below the separator bar //--(padVertical=15)//--use->.padBottom(0)//<-->dont use

            WHorizontalList columnsRow = slotsContent.add(theme.horizontalList()).expandX().padBottom(14).padTop(21).widget(); //<--- above &/or below the slots row//use-->.padBottom(14).padTop(21)

            for (int i = 0; i < 5; i++) {
                final int index = i;
                Setting<Block> slotSetting = slots[i];
                OrientationConfig orient = slotOrients[i];
                Block slotBlock = slotSetting.get();
                String btnText = (slotBlock == Blocks.AIR) ? "None" : "[+] " + slotBlock.getName().getString();

                WVerticalList col = columnsRow.add(theme.verticalList()).expandX().padBottom(0).widget();  //<-- inside the slot selection section (same as above)  //<---> don't use

//------------ ADDING SLOT 1-5 ON/OFF TOGGLE --------------------------------\\
                // Row 0: Slot Enable/Disable Checkbox (Above "Slot 1-5")
                Setting<Boolean> toggleSetting = slotEnabled[i];
                WCheckbox checkbox = col.add(theme.checkbox(toggleSetting.get())).center().padBottom(6).widget();
                checkbox.tooltip = "Toggle Slot " + (index + 1);
                checkbox.action = () -> toggleSetting.set(checkbox.checked);
//------------ END ADDING SLOT 1-5 ON/OFF TOGGLE --------------------------------\\
                // Row 1: Slot label
                col.add(theme.label("Slot " + (index + 1))).center().padBottom(12);  //<-- slot text # row //use-->.padBottom(12)
// Row 2: Block picker button
                WButton btn = col.add(theme.button(btnText)).expandX().padBottom(0).widget();  //<--- ?? .padBottom(?4.5?) //<--> dont use
                btn.tooltip = btnText;
                btn.action = () -> mc.setScreen(new BlockSettingScreen(theme, (BlockSetting) slotSetting));
// Row 3: Orientation cycle buttons
                if (slotBlock != Blocks.AIR && hasOrientationProps(slotBlock)) {
                    WHorizontalList orientRow = col.add(theme.horizontalList()).center().widget();  //<--- .padVertical(?)  evenly spaces inside individual selection section
                    addOrientationButtons(theme, orientRow, slotBlock, orient);
                }
// Row 4: Selected block icon
                if (slotBlock != Blocks.AIR) {
                    col.add(theme.item(slotBlock.asItem().getDefaultStack())).center().padTop(2.1);  //use-->.padTop(2)
                }
//--- NEW SLOT TOGGLE ON/OFF INDIVIDUAL RESET --- \
// Row 5: Individual reset button
                WButton slotReset = col.add(theme.button(GuiRenderer.RESET)).center().padTop(10.75).widget();
                slotReset.tooltip = "Reset Slot " + (index + 1);
                slotReset.action = () -> {
                    toggleSetting.set(false);
                    slotSetting.reset();
                    orient.reset();
                    triggerUIRebuild();
                };
//--- END NEW SLOT TOGGLE ON/OFF INDIVIDUAL RESET --- \
            }
        };
        rebuildLaneUI.run();
        return root;
    }
//<---------- END OF GET-WIDGET ----------------------->

    //--- NEW SAVE/LOAD EXPANDED STATE ---\\
    @Override
    public NbtCompound toTag() {
        NbtCompound tag = super.toTag();
        tag.putBoolean("legendSectionExpanded", legendSectionExpanded);
        tag.putBoolean("generalSectionExpanded", sgGeneral.sectionExpanded);
        tag.putBoolean("masterSectionExpanded", masterSectionExpanded);
        tag.putBoolean("slotsSectionExpanded", slotsSectionExpanded);
        tag.putBoolean("bindSectionExpanded", bindSectionExpanded);
        tag.putString("selectedProfile", selectedProfile);

        NbtCompound profilesTag = new NbtCompound();
        for (Map.Entry<String, List<SlotPreset>> entry : savedProfiles.entrySet()) {
            NbtList list = new NbtList();
            for (SlotPreset p : entry.getValue()) {
                NbtCompound itemTag = new NbtCompound();
                itemTag.putString("block", Registries.BLOCK.getId(p.block()).toString());
                itemTag.put("orient", p.orientTag().copy());
                list.add(itemTag);
            }
            profilesTag.put(entry.getKey(), list);
        }
        tag.put("savedProfiles", profilesTag);
        return tag;
    }

    @Override
    public Module fromTag(NbtCompound tag) {
        super.fromTag(tag);
        if (tag.contains("legendSectionExpanded")) legendSectionExpanded = tag.getBoolean("legendSectionExpanded");
        if (tag.contains("generalSectionExpanded"))
            sgGeneral.sectionExpanded = tag.getBoolean("generalSectionExpanded");
        if (tag.contains("masterSectionExpanded")) masterSectionExpanded = tag.getBoolean("masterSectionExpanded");
        if (tag.contains("slotsSectionExpanded")) slotsSectionExpanded = tag.getBoolean("slotsSectionExpanded");
        if (tag.contains("bindSectionExpanded")) bindSectionExpanded = tag.getBoolean("bindSectionExpanded");
        if (tag.contains("selectedProfile")) selectedProfile = tag.getString("selectedProfile");

        savedProfiles.clear();
        if (tag.contains("savedProfiles")) {
            NbtCompound profilesTag = tag.getCompound("savedProfiles");
            for (String key : profilesTag.getKeys()) {
                NbtList list = profilesTag.getList(key, NbtElement.COMPOUND_TYPE);
                List<SlotPreset> preset = new ArrayList<>();
                for (int i = 0; i < list.size(); i++) {
                    NbtCompound itemTag = list.getCompound(i);
                    Identifier id = Identifier.tryParse(itemTag.getString("block"));
                    Block b = (id != null && Registries.BLOCK.containsId(id)) ? Registries.BLOCK.get(id) : Blocks.AIR;
                    NbtCompound orientTag = itemTag.contains("orient") ? itemTag.getCompound("orient") : new NbtCompound();
                    preset.add(new SlotPreset(b, orientTag));
                }
                savedProfiles.put(key, preset);
            }
        }
        return this;
    }
    //--- END NEW SAVE/LOAD EXPANDED STATE ---\\

    private boolean hasOrientationProps(Block block) {
        BlockState s = block.getDefaultState();
        return s.contains(Properties.AXIS)
            || s.contains(Properties.HORIZONTAL_FACING)
            || s.contains(Properties.FACING)
            || s.contains(Properties.BLOCK_HALF)
            || s.contains(Properties.SLAB_TYPE)
            || s.contains(Properties.OPEN);
    }

    private void addOrientationButtons(GuiTheme theme, WHorizontalList parent, Block block, OrientationConfig cfg) {
        BlockState s = block.getDefaultState();

        // Logs / Basalt / Pillars: [Y], [F], [S]
        if (s.contains(Properties.AXIS)) {
            WButton axisBtn = parent.add(theme.button("[" + cfg.axis.name() + "]")).widget();
            axisBtn.tooltip = "Axis: Y=Up/Down, F=Forward, S=Side";
            axisBtn.action = () -> {
                AxisMode[] vals = AxisMode.values();
                cfg.axis = vals[(cfg.axis.ordinal() + 1) % vals.length];
                triggerUIRebuild();
            };
        }
        // Stairs / Trapdoors / Glazed Terracotta / etc.: [F], [K], [L], [R]
        if (s.contains(Properties.HORIZONTAL_FACING) || s.contains(Properties.FACING)) {
            WButton faceBtn = parent.add(theme.button("[" + cfg.face.name() + "]")).widget();
            faceBtn.tooltip = "Facing: F=Forward, K=Backward, L=Left, R=Right";
            faceBtn.action = () -> {
                FaceDir[] vals = FaceDir.values();
                cfg.face = vals[(cfg.face.ordinal() + 1) % vals.length];
                triggerUIRebuild();
            };
        }
        // Stairs / Slabs / Trapdoors: [B], [T]
        if (s.contains(Properties.BLOCK_HALF) || s.contains(Properties.SLAB_TYPE)) {
            WButton halfBtn = parent.add(theme.button("[" + cfg.half.name() + "]")).widget();
            halfBtn.tooltip = "Half: B=Bottom, T=Top";
            halfBtn.action = () -> {
                cfg.half = (cfg.half == HalfMode.B) ? HalfMode.T : HalfMode.B;
                triggerUIRebuild();
            };
        }
        // Trapdoors: [O], [C]
        if (s.contains(Properties.OPEN)) {
            WButton openBtn = parent.add(theme.button("[" + cfg.open.name() + "]")).widget();
            openBtn.tooltip = "Trapdoor State: O=Open, C=Closed";
            openBtn.action = () -> {
                cfg.open = (cfg.open == OpenMode.C) ? OpenMode.O : OpenMode.C;
                triggerUIRebuild();
            };
        }
    }

    //--- NEW FIX FOR GRAVE DIGGING BUG ---\\
    private int lockedY;

    @Override
    public void onActivate() {
        if (mc.player != null) {
            this.anchorX = mc.player.getBlockX();
            this.anchorZ = mc.player.getBlockZ();
            this.lockedY = mc.player.getBlockY() - 1;
            this.lastPlacedPos = mc.player.getBlockPos();
            this.lockedDir = mc.player.getHorizontalFacing();
            this.primaryBreakPos = null;
            this.primaryProgress = 0f;
            this.secondaryBreakPos = null;
            this.secondaryProgress = 0f;
        }
    }

//--- END NEW FIX FOR GRAVE DIGGING BUG ---\\

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;

        // 2. Use lockedDir instead of getForwardDirection() so looking around doesn't place blocks
        Direction forwardDir = this.lockedDir;
        int fwdX = forwardDir.getOffsetX();
        int fwdZ = forwardDir.getOffsetZ();
        int rightX = -fwdZ;
        int rightZ = fwdX;

        List<Integer> offsets = getOffsetsForWidth(width.get());

//--- NEW FIX FOR DIGGING OWN GRAVE BUG ---\\
        int currentFloorY = mc.player.getBlockY() - 1;
        if (currentFloorY > this.lockedY) {
            this.lockedY = currentFloorY;
        }
        int baseY = (mode.get() == Mode.Replace) ? this.lockedY : currentFloorY;
//--- NEW FIX FOR DIGGING OWN GRAVE BUG ---\\

        int playerX = mc.player.getBlockX();
        int playerZ = mc.player.getBlockZ();

//        int startStep = placeUnderFeet.get() ? 0 : 1;      //<--- controls when you start digging & more
        // Line 809: Skip step 0 (your standing row) when Replace mode is active
        int startStep = (mode.get() == Mode.Replace) ? 1 : (placeUnderFeet.get() ? 0 : 1);

        List<BlockPos> breakQueue = new ArrayList<>();
        List<TargetPlacement> placeQueue = new ArrayList<>();

        for (int step = startStep; step <= lookahead.get(); step++) {
            int cx = playerX + fwdX * step;
            int cz = playerZ + fwdZ * step;

            //--- NEW PLACEMENT DELAY ---\\
            if (useSpacing.get()) {
                int forwardDist = Math.abs((cx - anchorX) * fwdX + (cz - anchorZ) * fwdZ);
                if (forwardDist % (spacing.get() + 1) != 0) continue;
            }
            //--- END NEW PLACEMENT DELAY ---\\

            for (int offset : offsets) {
                BlockPos targetPos = new BlockPos(cx + rightX * offset, baseY, cz + rightZ * offset);
                Block desiredBlock = getBlockForOffset(offset);
                if (desiredBlock == Blocks.AIR) continue;

                OrientationConfig orient = getOrientForOffset(offset);
                BlockState state = mc.world.getBlockState(targetPos);

                // Toggle trapdoor open/closed if already placed as desiredBlock
                if (state.getBlock() == desiredBlock) {
                    if (state.contains(Properties.OPEN)) {
                        boolean wantOpen = (orient.open == OpenMode.O);
                        if (state.get(Properties.OPEN) != wantOpen) {
                            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                                new BlockHitResult(Vec3d.ofCenter(targetPos), Direction.UP, targetPos, false));
                            mc.player.swingHand(Hand.MAIN_HAND);
                        }
                    }
                    continue;
                }

                if (mode.get() == Mode.Replace && !state.isAir() && !state.isReplaceable()) {
                    Box blockSupportBox = new Box(targetPos).expand(0.01, 0.05, 0.01);
                    if (mc.player.getBoundingBox().intersects(blockSupportBox)) {
                        continue;
                    }

                    if (state.getHardness(mc.world, targetPos) < 0) continue;
                    breakQueue.add(targetPos);
                } else if (state.isAir() || state.isReplaceable()) {
                    placeQueue.add(new TargetPlacement(targetPos, desiredBlock, orient));
                }
            }
        }

        // Process breaking every tick (bypasses the 0.85 movement gate so multi-tick blocks actually break)
        if (mode.get() == Mode.Replace) {
            handleBreaking(breakQueue);
        }

        // 1. Only run placement when you actually move into a new block (or immediately after breaking a block)
        BlockPos currentPos = mc.player.getBlockPos();
        boolean movedEnough = true;
        if (this.lastPlacedPos != null && breakQueue.isEmpty() && primaryBreakPos == null && secondaryBreakPos == null) {
            boolean movedY = currentPos.getY() != this.lastPlacedPos.getY();
            double dx = Math.abs(mc.player.getX() - (this.lastPlacedPos.getX() + 0.5));
            double dz = Math.abs(mc.player.getZ() - (this.lastPlacedPos.getZ() + 0.5));

            movedEnough = movedY || dx >= 0.85 || dz >= 0.85;
        }

        if (movedEnough && !placeQueue.isEmpty()) {
            this.lastPlacedPos = currentPos;
            for (TargetPlacement tp : placeQueue) {
                processPlacement(tp.pos, tp.block, tp.orient, forwardDir);
            }
        }
    }

    private void handleBreaking(List<BlockPos> breakQueue) {
        // Clear targets if already broken or outside current footprint
        if (primaryBreakPos != null && (mc.world.getBlockState(primaryBreakPos).isAir() || !breakQueue.contains(primaryBreakPos))) {
            primaryBreakPos = null;
            primaryProgress = 0f;
            this.lastPlacedPos = null; // Forces next tick to immediately place the replacement block!
        }
        if (secondaryBreakPos != null && (mc.world.getBlockState(secondaryBreakPos).isAir() || !breakQueue.contains(secondaryBreakPos))) {
            secondaryBreakPos = null;
            secondaryProgress = 0f;
            this.lastPlacedPos = null; // Forces next tick to immediately place the replacement block!
        }

        // Assign new targets from the queue
        for (BlockPos pos : breakQueue) {
            if (primaryBreakPos == null && !pos.equals(secondaryBreakPos)) {
                primaryBreakPos = pos;
                primaryProgress = 0f;
                if (fastBreak.get()) {
                    sendStartBreak(primaryBreakPos);
                }
            } else if (doubleMine.get() && secondaryBreakPos == null && !pos.equals(primaryBreakPos)) {
                secondaryBreakPos = pos;
                secondaryProgress = 0f;
                sendStartBreak(secondaryBreakPos);
            }
        }

        // --- Secondary Slot (Silent Packet Mine for Double-Mine) ---
        if (doubleMine.get() && secondaryBreakPos != null) {
            BlockState secState = mc.world.getBlockState(secondaryBreakPos);
            FindItemResult bestTool = InvUtils.findFastestTool(secState);
            int prevSlot = mc.player.getInventory().selectedSlot;
            if (bestTool.found()) InvUtils.swap(bestTool.slot(), false);

            secondaryProgress += secState.calcBlockBreakingDelta(mc.player, mc.world, secondaryBreakPos);
            if (secondaryProgress >= 1.0f) {
                sendStopBreak(secondaryBreakPos);
                secondaryBreakPos = null;
                secondaryProgress = 0f;
                this.lastPlacedPos = null; // Forces next tick to immediately place the replacement block!
            }

            if (bestTool.found()) InvUtils.swap(prevSlot, false);
        }

        // --- Primary Slot ---
        if (primaryBreakPos != null) {
            BlockPos target = primaryBreakPos;
            BlockState state = mc.world.getBlockState(target);
            FindItemResult bestTool = InvUtils.findFastestTool(state);

            Runnable mineAction = () -> {
                if (bestTool.found()) InvUtils.swap(bestTool.slot(), false);

                if (fastBreak.get()) {
                    primaryProgress += state.calcBlockBreakingDelta(mc.player, mc.world, target);
                    mc.player.swingHand(Hand.MAIN_HAND);
                    if (primaryProgress >= 1.0f) {
                        sendStopBreak(target);
                        primaryBreakPos = null;
                        primaryProgress = 0f;
                        this.lastPlacedPos = null; // Forces next tick to immediately place the replacement block!
                    }
                } else {
                    BlockUtils.breakBlock(target, true);
                }
            };

            if (rotate.get()) {
                Rotations.rotate(Rotations.getYaw(target), Rotations.getPitch(target), 50, mineAction);
            } else {
                mineAction.run();
            }
        }
    }

    private void sendStartBreak(BlockPos pos) {
        mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
            PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, Direction.UP
        ));
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private void sendStopBreak(BlockPos pos) {
        mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
            PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, Direction.UP
        ));
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private void processPlacement(BlockPos pos, Block desiredBlock, OrientationConfig orient, Direction forwardDir) {
        FindItemResult item = InvUtils.findInHotbar(stack -> Block.getBlockFromItem(stack.getItem()) == desiredBlock);
        if (!item.found()) {
            item = InvUtils.find(stack -> Block.getBlockFromItem(stack.getItem()) == desiredBlock);
            if (item.found()) {
                InvUtils.move().from(item.slot()).toHotbar(mc.player.getInventory().selectedSlot);
                item = InvUtils.findInHotbar(stack -> Block.getBlockFromItem(stack.getItem()) == desiredBlock);
            }
        }
        if (item.found()) {
            placeWithOrientation(pos, item, desiredBlock, orient, forwardDir);
        }
    }

    private record TargetPlacement(BlockPos pos, Block block, OrientationConfig orient) {
    }

    private void placeWithOrientation(BlockPos pos, FindItemResult item, Block block, OrientationConfig orient, Direction forwardDir) {
        BlockState def = block.getDefaultState();

        float targetYaw = getYawForFace(forwardDir, orient.face);
        float targetPitch = mc.player.getPitch();

        if (def.contains(Properties.AXIS)) {
            if (orient.axis == AxisMode.Y) {
                targetPitch = 90f;
            } else if (orient.axis == AxisMode.F) {
                targetYaw = directionToYaw(forwardDir);
                targetPitch = 0f;
            } else {
                targetYaw = directionToYaw(forwardDir.rotateYClockwise());
                targetPitch = 0f;
            }
        }

        final float finalYaw = targetYaw;
        final float finalPitch = targetPitch;

        // Special handling for PillarBlock (Logs, Basalt, Quartz Pillars):
        // Minecraft determines AXIS strictly from the BlockHitResult's hitFace axis.
        if (def.contains(Properties.AXIS)) {
            Direction desiredHitFace = switch (orient.axis) {
                case Y -> Direction.UP;
                case F -> forwardDir;
                case S -> forwardDir.rotateYClockwise();
            };

            BlockPos supportPos = pos.offset(desiredHitFace.getOpposite());
            boolean hasSupport = !mc.world.getBlockState(supportPos).isReplaceable();

            BlockPos clickTarget = hasSupport ? supportPos : pos;
            Vec3d hitVec = Vec3d.ofCenter(clickTarget).add(
                desiredHitFace.getOffsetX() * 0.5,
                desiredHitFace.getOffsetY() * 0.5,
                desiredHitFace.getOffsetZ() * 0.5
            );

            Rotations.rotate(finalYaw, finalPitch, 50, () -> {
                int prevSlot = mc.player.getInventory().selectedSlot;
                InvUtils.swap(item.slot(), false);

                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                    new BlockHitResult(hitVec, desiredHitFace, clickTarget, false));
                mc.player.swingHand(Hand.MAIN_HAND);

                InvUtils.swap(prevSlot, false);
            });
            return;
        }

        // Standard handling for Stairs, Slabs, Trapdoors, Glazed Terracotta, etc.
        Direction placeSide = findNeighborSide(pos);
        if (placeSide != null) {
            BlockPos neighbor = pos.offset(placeSide);
            Direction hitFace = placeSide.getOpposite();
            double hitY = (orient.half == HalfMode.T) ? 0.75 : 0.25;
            Vec3d hitVec = new Vec3d(
                neighbor.getX() + 0.5 + hitFace.getOffsetX() * 0.5,
                neighbor.getY() + hitY,
                neighbor.getZ() + 0.5 + hitFace.getOffsetZ() * 0.5
            );

            Rotations.rotate(finalYaw, finalPitch, 50, () -> {
                int prevSlot = mc.player.getInventory().selectedSlot;
                InvUtils.swap(item.slot(), false);

                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                    new BlockHitResult(hitVec, hitFace, neighbor, false));
                mc.player.swingHand(Hand.MAIN_HAND);

                InvUtils.swap(prevSlot, false);
            });
        } else {
            Rotations.rotate(finalYaw, finalPitch, 50, () ->
                BlockUtils.place(pos, item, false, 50, true)
            );
        }
    }

    private Direction findNeighborSide(BlockPos pos) {
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN, Direction.UP}) {
            if (!mc.world.getBlockState(pos.offset(dir)).isReplaceable()) {
                return dir;
            }
        }
        return null;
    }

    private float getYawForFace(Direction forwardDir, FaceDir face) {
        Direction targetDir = switch (face) {
            case F -> forwardDir;
            case K -> forwardDir.getOpposite();
            case L -> forwardDir.rotateYCounterclockwise();
            case R -> forwardDir.rotateYClockwise();
        };
        return directionToYaw(targetDir);
    }

    private float directionToYaw(Direction dir) {
        return switch (dir) {
            case SOUTH -> 0f;
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> 0f;
        };
    }

    private Direction getForwardDirection() {
        Vec3d vel = mc.player.getVelocity();
        double horizSq = vel.x * vel.x + vel.z * vel.z;

        if (horizSq > 0.0025) {
            if (Math.abs(vel.x) >= Math.abs(vel.z)) {
                return vel.x >= 0 ? Direction.EAST : Direction.WEST;
            } else {
                return vel.z >= 0 ? Direction.SOUTH : Direction.NORTH;
            }
        }
        return mc.player.getHorizontalFacing();
    }

    private List<Integer> getOffsetsForWidth(int w) {
        return switch (w) {
            case 1 -> List.of(0);
            case 2 -> List.of(0, -1);
            case 3 -> List.of(0, -1, 1);
            case 4 -> List.of(0, -1, 1, -2);
            case 5 -> List.of(0, -1, 1, -2, 2);
            default -> List.of(0);
        };
    }

    //--- new setup for toggle on/off ---\\
    private Block getBlockForOffset(int offset) {
        int slotIndex = switch (offset) {
            case -2 -> 0;
            case -1 -> 1;
            case 0 -> 2;
            case 1 -> 3;
            case 2 -> 4;
            default -> 2;
        };

        if (!slotEnabled[slotIndex].get()) return Blocks.AIR;
        if (masterBlock.get() != Blocks.AIR) return masterBlock.get();

        return switch (slotIndex) {
            case 0 -> blockSlot1.get();
            case 1 -> blockSlot2.get();
            case 2 -> blockSlot3.get();
            case 3 -> blockSlot4.get();
            case 4 -> blockSlot5.get();
            default -> blockSlot3.get();
        };
    }
//--- new setup for toggle on/off ---\\

    private OrientationConfig getOrientForOffset(int offset) {
        if (masterBlock.get() != Blocks.AIR) return masterOrient;
        return switch (offset) {
            case -2 -> slotOrients[0];
            case -1 -> slotOrients[1];
            case 0 -> slotOrients[2];
            case 1 -> slotOrients[3];
            case 2 -> slotOrients[4];
            default -> slotOrients[2];
        };
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (!doubleMine.get() || !renderTargets.get()) return;

        if (primaryBreakPos != null) {
            SettingColor c1 = target1Color.get();
            SettingColor line1 = new SettingColor(c1.r, c1.g, c1.b, 255);
            event.renderer.box(primaryBreakPos, c1, line1, ShapeMode.Both, 0);
        }

        if (secondaryBreakPos != null) {
            SettingColor c2 = target2Color.get();
            SettingColor line2 = new SettingColor(c2.r, c2.g, c2.b, 255);
            event.renderer.box(secondaryBreakPos, c2, line2, ShapeMode.Both, 0);
        }
    }
}
