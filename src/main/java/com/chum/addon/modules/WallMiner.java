package com.chum.addon.modules;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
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
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.BlockState;
import net.minecraft.client.util.InputUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class WallMiner extends Module {
    // Separate Settings containers so we can place padded dividers between sections
    // without any hidden BoolSettings inflating section height on startup
    private final Settings doubleMineSettings = new Settings();
    private final Settings movementSettings = new Settings();

    private final SettingGroup sgDoubleMine = doubleMineSettings.createGroup("DoubleMine Settings");
    private final SettingGroup sgMovement = movementSettings.createGroup("Movement Settings");

    // --- DoubleMine Settings ---
    private final Setting<Boolean> doubleMine = sgDoubleMine.add(new BoolSetting.Builder()
        .name("double-mine")
        .description("Forces a concurrent split packet mine on a secondary target.")
        .defaultValue(false)
        .build()
    );

    //-- NEW TARGET COLOR TOGGLE --\\
    private final Setting<Boolean> renderTargets = sgDoubleMine.add(new BoolSetting.Builder()
        .name("render-targets")
        .description("Renders colored outlines and fills on active Double-Mine targets.")
        .defaultValue(true)
        .build()
    );
//-- END NEW TARGET COLOR TOGGLE --\\

    //-- UPDATED FOR TOGGLE ON/OFF ---\\
    private final Setting<SettingColor> target1Color = sgDoubleMine.add(new ColorSetting.Builder()
        .name("target-1-color")
        .description("The color overlay for the primary mining target block.")
        .defaultValue(new SettingColor(255, 0, 0, 75))
        .build()
    );

    private final Setting<SettingColor> target2Color = sgDoubleMine.add(new ColorSetting.Builder()
        .name("target-2-color")
        .description("The color overlay for the secondary double-mine target block.")
        .defaultValue(new SettingColor(0, 0, 255, 75))
        .build()
    );

//-- UPDATED FOR TOGGLE ON/OFF ---\\

    // --- Movement Settings ---
    private final Setting<Boolean> walkForward = sgMovement.add(new BoolSetting.Builder()
        .name("walk-forward")
        .description("Automatically walks forward while mining.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> fastBreak = sgMovement.add(new BoolSetting.Builder()
        .name("fast-break")
        .description("Instantly completes block destruction layers sequentially.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> maxDistanceAhead = sgMovement.add(new IntSetting.Builder()
        .name("distance-ahead")
        .description("How many blocks ahead of you to mine the 7x7 grid.")
        .defaultValue(3)
        .min(1)
        .max(7)
        .sliderMin(1)
        .sliderMax(7)
        .build()
    );

    //-- NEW ROTATION TOGGLE --\\
    private final Setting<Boolean> rotate = sgMovement.add(new BoolSetting.Builder()
        .name("rotate")
        .description("Rotates toward active targets using Grim-safe silent rotations.")
        .defaultValue(true)
        .build()
    );
//-- END NEW ROTATION TOGGLE --\\

    // 7x7 Grid & Saved Profiles State
    private final boolean[] matrix = new boolean[49];
    private final WCheckbox[] uiCheckboxCache = new WCheckbox[49];
    private final Map<String, String> savedProfiles = new LinkedHashMap<>();
    private String selectedProfile = "";

    // Track open/collapsed state across game restarts
    private boolean doubleMineExpanded = false;
    private boolean movementExpanded = false;
    private boolean profileExpanded = false;
    public boolean bindExpanded = true; // Meteor defaults the Bind section to open
    public WSection bindSection = null;

    // Audio / target tracking
    private BlockPos lastTarget1 = null;
    private BlockPos lastTarget2 = null;
    private float progress1 = 0f;
    private float progress2 = 0f;


    public WallMiner(Category category) {
        super(category, "wall-miner", "Digs a selectable 7x7 grid layout in front of you safely.");
        Arrays.fill(matrix, true);
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WVerticalList list = theme.verticalList();

        // Sync saved expansion state to the SettingGroups before rendering
        sgDoubleMine.sectionExpanded = doubleMineExpanded;
        sgMovement.sectionExpanded = movementExpanded;

        // 1. DoubleMine Settings Section
        WWidget dmWidget = list.add(theme.settings(doubleMineSettings)).expandX().padTop(7).widget();  //<-- GOES AROUND THE SECTION DROPDOWN
        padInnerSection(dmWidget, 8, 6, 4, expanded -> {
            doubleMineExpanded = expanded;
            sgDoubleMine.sectionExpanded = expanded;
        });

        // 2. Padded Divider between DoubleMine & Movement Settings
        list.add(theme.horizontalSeparator()).padVertical(7).expandX();

        // 3. Movement Settings Section
        WWidget mvWidget = list.add(theme.settings(movementSettings)).expandX().widget();  //<-- GOES AROUND THE SECTION DROPDOWN
        padInnerSection(mvWidget, 8, 6, 4, expanded -> {
            movementExpanded = expanded;
            sgMovement.sectionExpanded = expanded;
        });

        // 4. Padded Divider above Profile Section
        list.add(theme.horizontalSeparator()).padVertical(7).expandX();

        // 5. Padded Save / Load / Delete Profile Section (uses saved profileExpanded state)
        WVerticalList profileWrapper = list.add(theme.verticalList()).expandX().widget();
        buildProfileSection(theme, profileWrapper, profileExpanded);

        // 6. Padded Divider above Grid Pattern
        list.add(theme.horizontalSeparator()).padVertical(7).expandX();

        // 7. 7x7 Mining Grid Pattern Section
        list.add(theme.label("--- 7x7 Mining Grid Pattern ---")).centerX();
        list.add(theme.label("-- Select Pattern --")).centerX();

        WHorizontalList buttonRow = list.add(theme.horizontalList()).padVertical(2).centerX().widget();

        WButton resetBtn = buttonRow.add(theme.button("Reset (All True)")).widget();
        resetBtn.action = () -> updateAllCheckboxes(true);

        WButton clearBtn = buttonRow.add(theme.button("Clear All (False)")).widget();
        clearBtn.action = () -> updateAllCheckboxes(false);

        WTable table = list.add(theme.table()).padTop(2).centerX().widget();
        for (int i = 0; i < 49; i++) {
            final int index = i;
            uiCheckboxCache[index] = table.add(theme.checkbox(matrix[index])).widget();
            uiCheckboxCache[index].action = () -> matrix[index] = uiCheckboxCache[index].checked;

            if ((i + 1) % 7 == 0) {
                table.row();
            }
        }

        // 8. Padded Divider Bar under Grid Pattern (right above Meteor's Bind section)
        list.add(theme.horizontalSeparator()).padTop(6).padBottom(2).expandX();

        return list;
    }

    private void padInnerSection(WWidget settingsWidget, int top, int bottom, int horizontal, java.util.function.Consumer<Boolean> onToggle) {
        if (settingsWidget instanceof meteordevelopment.meteorclient.gui.widgets.containers.WContainer root) {
            for (var cell : root.cells) {
                if (cell.widget() instanceof WSection section) {
                    section.action = () -> onToggle.accept(section.isExpanded());
                    // Index 0 is the collapsible header; indices 1+ are the inner body rows
                    for (int i = 1; i < section.cells.size(); i++) {
                        section.cells.get(i).padTop(top).padBottom(bottom).padHorizontal(horizontal);
                    }
                }
            }
        }
    }

    private void buildProfileSection(GuiTheme theme, WVerticalList wrapper, boolean expanded) {
        wrapper.clear();
        profileExpanded = expanded;

        // Create WSection cleanly so the title stays at the top and never overlaps when collapsed
        WSection profileSection = wrapper.add(theme.section("Profile Settings", expanded)).expandX().widget(); //<-- top = above the section bar & bottom = inside the section
        profileSection.action = () -> profileExpanded = profileSection.isExpanded();

        // Row 1: Profile Name TextBox + Save Button
        WVerticalList body = profileSection.add(theme.verticalList())
            .padTop(8)        // <-- space between section header and Row 1
            .padBottom(6)     // <-- space between Row 2 and bottom of section
            .padHorizontal(4) // <-- left & right inner margin
            .expandX()
            .widget();

        WTable profileTable = body.add(theme.table()).expandX().widget();

        profileTable.add(theme.label("Name:")).padBottom(4); //<-- space between Row 1 and Row 2
        WTextBox nameInput = profileTable.add(theme.textBox(selectedProfile)).minWidth(120).padBottom(4).expandX().widget();
        WButton saveBtn = profileTable.add(theme.button("Save")).padBottom(4).widget();
        profileTable.row();

        saveBtn.action = () -> {
            String name = nameInput.get().trim();
            if (name.isEmpty()) {
                warning("Enter a profile name first.");
                return;
            }

            savedProfiles.put(name, encodeMatrix());
            selectedProfile = name;
            info("Saved WallMiner profile '%s'.", name);
            buildProfileSection(theme, wrapper, true);
        };

        // Row 2: Profile Dropdown + Load & Delete Buttons (always visible)
        profileTable.add(theme.label("Saved:"));  //-- bottom = inner top = between button rows

        String[] names = savedProfiles.isEmpty()
            ? new String[]{"None"}
            : savedProfiles.keySet().toArray(new String[0]);

        String currentChoice = savedProfiles.containsKey(selectedProfile)
            ? selectedProfile
            : names[0];

        WDropdown<String> dropdown = profileTable.add(theme.dropdown(names, currentChoice)).expandX().widget(); // around button row 2
        dropdown.action = () -> {
            if (savedProfiles.containsKey(dropdown.get())) {
                selectedProfile = dropdown.get();
            }
        };

        WHorizontalList actionBtns = profileTable.add(theme.horizontalList()).widget();

        WButton loadBtn = actionBtns.add(theme.button("Load")).widget();
        loadBtn.action = () -> {
            String choice = dropdown.get();
            String pattern = savedProfiles.get(choice);
            if (pattern != null) {
                selectedProfile = choice;
                nameInput.set(choice);
                decodeMatrix(pattern);
                info("Loaded WallMiner profile '%s'.", choice);
            } else {
                warning("No saved profile selected to load.");
            }
        };

        WButton deleteBtn = actionBtns.add(theme.button("Delete")).widget();
        deleteBtn.action = () -> {
            String choice = dropdown.get();
            if (savedProfiles.containsKey(choice)) {
                savedProfiles.remove(choice);
                selectedProfile = savedProfiles.isEmpty() ? "" : savedProfiles.keySet().iterator().next();
                info("Deleted WallMiner profile '%s'.", choice);
                buildProfileSection(theme, wrapper, true);
            } else {
                warning("No saved profile selected to delete.");
            }
        };
    }

    private void updateAllCheckboxes(boolean state) {
        for (int i = 0; i < 49; i++) {
            matrix[i] = state;
            if (uiCheckboxCache[i] != null) {
                uiCheckboxCache[i].checked = state;
            }
        }
    }

    private String encodeMatrix() {
        StringBuilder sb = new StringBuilder(49);
        for (boolean cell : matrix) {
            sb.append(cell ? '1' : '0');
        }
        return sb.toString();
    }

    private void decodeMatrix(String data) {
        if (data == null || data.length() != 49) return;
        for (int i = 0; i < 49; i++) {
            boolean state = data.charAt(i) == '1';
            matrix[i] = state;
            if (uiCheckboxCache[i] != null) {
                uiCheckboxCache[i].checked = state;
            }
        }
    }

    @Override
    public NbtCompound toTag() {
        NbtCompound tag = super.toTag();

        // Save keybind & module toggle options explicitly
        tag.put("keybind", keybind.toTag());
        tag.putBoolean("toggleOnBindRelease", toggleOnBindRelease);
        tag.putBoolean("chatFeedback", chatFeedback);

        // Save open/collapsed section states
        if (bindSection != null) {
            bindExpanded = bindSection.isExpanded();
        }
        doubleMineExpanded = sgDoubleMine.sectionExpanded;
        movementExpanded = sgMovement.sectionExpanded;

        tag.putBoolean("doubleMineExpanded", doubleMineExpanded);
        tag.putBoolean("movementExpanded", movementExpanded);
        tag.putBoolean("profileExpanded", profileExpanded);
        tag.putBoolean("bindExpanded", bindExpanded);

        tag.put("doubleMineSettings", doubleMineSettings.toTag());
        tag.put("movementSettings", movementSettings.toTag());
        tag.putString("activeMatrix", encodeMatrix());
        tag.putString("selectedProfile", selectedProfile);

        NbtCompound profilesTag = new NbtCompound();
        for (Map.Entry<String, String> entry : savedProfiles.entrySet()) {
            profilesTag.putString(entry.getKey(), entry.getValue());
        }
        tag.put("savedProfiles", profilesTag);
        return tag;
    }

    @Override
    public Module fromTag(NbtCompound tag) {
        super.fromTag(tag);

        // Restore keybind & module toggle options explicitly
        if (tag.contains("keybind")) {
            keybind.fromTag(tag.getCompound("keybind"));
        }
        if (tag.contains("toggleOnBindRelease")) {
            toggleOnBindRelease = tag.getBoolean("toggleOnBindRelease");
        }
        if (tag.contains("chatFeedback")) {
            chatFeedback = tag.getBoolean("chatFeedback");
        }

        if (tag.contains("doubleMineSettings")) {
            doubleMineSettings.fromTag(tag.getCompound("doubleMineSettings"));
        }
        if (tag.contains("movementSettings")) {
            movementSettings.fromTag(tag.getCompound("movementSettings"));
        }

        // Restore open/collapsed section states
        if (tag.contains("doubleMineExpanded")) {
            doubleMineExpanded = tag.getBoolean("doubleMineExpanded");
            sgDoubleMine.sectionExpanded = doubleMineExpanded;
        }
        if (tag.contains("movementExpanded")) {
            movementExpanded = tag.getBoolean("movementExpanded");
            sgMovement.sectionExpanded = movementExpanded;
        }
        if (tag.contains("profileExpanded")) {
            profileExpanded = tag.getBoolean("profileExpanded");
        }
        if (tag.contains("bindExpanded")) {
            bindExpanded = tag.getBoolean("bindExpanded");
        }

        if (tag.contains("activeMatrix")) {
            decodeMatrix(tag.getString("activeMatrix"));
        }
        if (tag.contains("selectedProfile")) {
            selectedProfile = tag.getString("selectedProfile");
        }
        if (tag.contains("savedProfiles")) {
            savedProfiles.clear();
            NbtCompound profilesTag = tag.getCompound("savedProfiles");
            for (String key : profilesTag.getKeys()) {
                savedProfiles.put(key, profilesTag.getString(key));
            }
        }
        return this;
    }

    @Override
    public void onActivate() {
        lastTarget1 = null;
        lastTarget2 = null;
        progress1 = 0f;
        progress2 = 0f;
    }

    @Override
    public void onDeactivate() {
        if (mc.options.forwardKey.isPressed()) {
            mc.options.forwardKey.setPressed(false);
        }
        if (mc.interactionManager != null && mc.player != null) {
            mc.interactionManager.cancelBlockBreaking();
        }
        lastTarget1 = null;
        lastTarget2 = null;
        progress1 = 0f;
        progress2 = 0f;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            return;
        }
        Direction facing = mc.player.getHorizontalFacing();
        BlockPos playerPos = mc.player.getBlockPos();
        List<BlockPos> miningTargets = getMiningGrid(playerPos, facing);
        BlockPos target1 = null;
        BlockPos target2 = null;
        boolean isFastBreakEnabled = Boolean.TRUE.equals(fastBreak.get());
        boolean isDoubleMineEnabled = Boolean.TRUE.equals(doubleMine.get());
        for (BlockPos pos : miningTargets) {
            if (!mc.world.getBlockState(pos).isAir()) {
                if (target1 == null) {
                    target1 = pos;
                    if (!isDoubleMineEnabled) break;
                } else if (target2 == null && !pos.equals(target1)) {
                    target2 = pos;
                    break;
                }
            }
        }
        boolean blocksLeftToMine = (target1 != null);

// Target 1 Mining Sequence
        if (target1 != null) {
            Direction side = facing.getOpposite();
            BlockState state1 = mc.world.getBlockState(target1);
            if (!target1.equals(lastTarget1)) {
                mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, target1, side));
                mc.player.swingHand(Hand.MAIN_HAND);
                if (isFastBreakEnabled) {
                    mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, target1, side));
                    if (!state1.isAir()) {
                        mc.world.playSound(mc.player, target1, state1.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, 1.0f, 1.0f);
                    }
                }
                lastTarget1 = target1;
            }
            if (!isFastBreakEnabled) {
                mc.interactionManager.updateBlockBreakingProgress(target1, side);
            }
        } else {
            lastTarget1 = null;
        }

// Target 2 (Double Mine) Sequence
        if (isDoubleMineEnabled && target2 != null) {
            Direction side = facing.getOpposite();
            BlockState state2 = mc.world.getBlockState(target2);
            if (!target2.equals(lastTarget2)) {
                mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, target2, side));
                mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, target2, side));
                mc.player.swingHand(Hand.MAIN_HAND);
                if (!state2.isAir()) {
                    mc.world.playSound(mc.player, target2, state2.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, 1.0f, 1.0f);
                }
                lastTarget2 = target2;
            }
        } else {
            lastTarget2 = null;
        }

// Auto-Walk Forward Logic
        if (walkForward.get()) {
            long windowHandle = mc.getWindow().getHandle();
            boolean physicallyPressingW = InputUtil.isKeyPressed(windowHandle, GLFW.GLFW_KEY_W);
            boolean physicallyPressingS = InputUtil.isKeyPressed(windowHandle, GLFW.GLFW_KEY_S);
            boolean physicallyPressingA = InputUtil.isKeyPressed(windowHandle, GLFW.GLFW_KEY_A);
            boolean physicallyPressingD = InputUtil.isKeyPressed(windowHandle, GLFW.GLFW_KEY_D);
            boolean holdingManualMovement = physicallyPressingW || physicallyPressingS || physicallyPressingA || physicallyPressingD;
            if (holdingManualMovement) {
                if (!physicallyPressingW && mc.options.forwardKey.isPressed()) {
                    mc.options.forwardKey.setPressed(false);
                }
            } else {
                BlockPos directlyInFrontEye = playerPos.offset(facing).up();
                BlockPos directlyInFrontFoot = playerPos.offset(facing);
                boolean pathClear = mc.world.getBlockState(directlyInFrontEye).isAir()
                    && mc.world.getBlockState(directlyInFrontFoot).isAir();
                mc.options.forwardKey.setPressed(pathClear && !blocksLeftToMine);
            }
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null) return;
        Direction facing = mc.player.getHorizontalFacing();
        BlockPos playerPos = mc.player.getBlockPos();
        List<BlockPos> miningTargets = getMiningGrid(playerPos, facing);
        BlockPos target1 = null;
        BlockPos target2 = null;
        boolean isDoubleMineEnabled = Boolean.TRUE.equals(doubleMine.get());
        for (BlockPos pos : miningTargets) {
            if (!mc.world.getBlockState(pos).isAir()) {
                if (target1 == null) {
                    target1 = pos;
                    if (!isDoubleMineEnabled) break;
                } else if (target2 == null && !pos.equals(target1)) {
                    target2 = pos;
                    break;
                }
            }
        }

        SettingColor t1Color = target1Color.get();
        SettingColor t2Color = target2Color.get();
        if (target1 != null && !mc.world.getBlockState(target1).isAir()) {
            event.renderer.box(target1, t1Color, t1Color, ShapeMode.Both, 0);
        }
        if (target2 != null && !mc.world.getBlockState(target2).isAir()) {
            event.renderer.box(target2, t2Color, t2Color, ShapeMode.Both, 0);
        }
    }

    private List<BlockPos> getMiningGrid(BlockPos playerPos, Direction facing) {
        List<BlockPos> grid = new ArrayList<>();
        Direction right = facing.rotateYClockwise();
        int rX = right.getOffsetX();
        int rZ = right.getOffsetZ();
        for (int distanceAhead = 1; distanceAhead <= maxDistanceAhead.get(); distanceAhead++) {
            boolean blocksFoundInLayer = false;
            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < 7; col++) {
                    int index = (row * 7) + col;
                    if (matrix[index]) {
                        int hOffset = col - 3;
                        int yOffset = 6 - row;
                        int x = playerPos.getX() + (facing.getOffsetX() * distanceAhead) + (rX * hOffset);
                        int y = playerPos.getY() + yOffset;
                        int z = playerPos.getZ() + (facing.getOffsetZ() * distanceAhead) + (rZ * hOffset);
                        BlockPos pos = new BlockPos(x, y, z);
                        grid.add(pos);
                        if (mc.world != null && !mc.world.getBlockState(pos).isAir()) {
                            blocksFoundInLayer = true;
                        }
                    }
                }
            }
            if (blocksFoundInLayer) {
                break;
            }
        }
        return grid;
    }
}
