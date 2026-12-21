package com.chum.addon.modules;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class BlockDisguise extends Module {
    private final SettingGroup sgBedrock = settings.createGroup("Bedrock");
    private final SettingGroup sgOres = settings.createGroup("Ores");
    private final SettingGroup sgDeepslateOres = settings.createGroup("Deepslate Ores");
    private final SettingGroup sgNether = settings.createGroup("Nether");

    // --- Collapse States & Profile Manager --- \\
    public boolean bedrockExpanded = true;
    public boolean oresExpanded = true;
    public boolean deepslateOresExpanded = true;
    public boolean netherExpanded = true;
    public boolean profilesExpanded = true;
    public boolean resetExpanded = true;
    public boolean bindExpanded = true;
    public String selectedProfile = "";

    public File getProfilesFolder() {
        File folder = new File(MeteorClient.FOLDER, "block-manager-profiles");
        if (!folder.exists()) folder.mkdirs();
        return folder;
    }

    public List<String> getProfileNames() {
        List<String> names = new ArrayList<>();
        File[] files = getProfilesFolder().listFiles((dir, name) -> name.endsWith(".nbt"));
        if (files != null) {
            for (File f : files) {
                names.add(f.getName().substring(0, f.getName().length() - 4));
            }
        }
        names.sort(String::compareToIgnoreCase);
        return names;
    }

    public void saveProfile(String name) {
        if (name == null || name.isBlank()) return;
        String clean = name.trim().replaceAll("[^a-zA-Z0-9 _-]", "");
        if (clean.isEmpty()) return;
        try {
            Path path = new File(getProfilesFolder(), clean + ".nbt").toPath();
            NbtIo.write(settings.toTag(), path);
            selectedProfile = clean;
            info("Saved profile '" + clean + "'.");
        } catch (Exception e) {
            error("Failed to save profile: " + e.getMessage());
        }
    }

    public void loadProfile(String name) {
        if (name == null || name.isBlank()) return;
        File file = new File(getProfilesFolder(), name + ".nbt");
        if (!file.exists()) return;
        try {
            NbtCompound tag = NbtIo.read(file.toPath());
            if (tag != null) {
                settings.fromTag(tag);
                selectedProfile = name;
                refreshGuiAndChunks();
                info("Loaded profile '" + name + "'.");
            }
        } catch (Exception e) {
            error("Failed to load profile: " + e.getMessage());
        }
    }

    public void deleteProfile(String name) {
        if (name == null || name.isBlank()) return;
        File file = new File(getProfilesFolder(), name + ".nbt");
        if (file.exists() && file.delete()) {
            if (selectedProfile.equals(name)) selectedProfile = "";
            info("Deleted profile '" + name + "'.");
        }
    }

    // --- Bedrock Settings --- \\
    public final Setting<Boolean> replaceBedrock = sgBedrock.add(new BoolSetting.Builder()
        .name("replace-bedrock")
        .description("Replaces bedrock with the selected block.")
        .defaultValue(false)
        .onChanged(v -> reloadChunks())
        .build()
    );

    public final Setting<Block> bedrockReplacement = sgBedrock.add(new BlockSetting.Builder()
        .name("bedrock-replacement-block")
        .description("The block model to render in place of bedrock.")
        .defaultValue(Blocks.BARRIER)
        .onChanged(block -> reloadChunks())
        .build()
    );

    // --- Regular Ore Settings --- \\
    public final Setting<Boolean> replaceOres = sgOres.add(new BoolSetting.Builder()
        .name("replace-ores")
        .description("Replaces selected standard ores with the ore replacement block.")
        .defaultValue(false)
        .onChanged(v -> reloadChunks())
        .build()
    );

    public final Setting<Block> oreReplacement = sgOres.add(new BlockSetting.Builder()
        .name("ore-replacement-block")
        .description("The block model to render in place of standard ores.")
        .defaultValue(Blocks.BARRIER)
        .onChanged(block -> reloadChunks())
        .build()
    );

    public final Setting<List<Block>> targetOres = sgOres.add(new BlockListSetting.Builder()
        .name("target-ores")
        .description("Which standard ore blocks to disguise.")
        .defaultValue(
            Blocks.COAL_ORE,
            Blocks.IRON_ORE,
            Blocks.COPPER_ORE,
            Blocks.GOLD_ORE,
            Blocks.REDSTONE_ORE,
            Blocks.EMERALD_ORE,
            Blocks.LAPIS_ORE,
            Blocks.DIAMOND_ORE,
            Blocks.NETHER_GOLD_ORE,
            Blocks.NETHER_QUARTZ_ORE,
            Blocks.ANCIENT_DEBRIS
        )
        .onChanged(list -> reloadChunks())
        .build()
    );

    // --- Deepslate Ore Settings --- \\
    public final Setting<Boolean> replaceDeepslateOres = sgDeepslateOres.add(new BoolSetting.Builder()
        .name("replace-deepslate-ores")
        .description("Replaces selected deepslate ores with the deepslate ore replacement block.")
        .defaultValue(false)
        .onChanged(v -> reloadChunks())
        .build()
    );

    public final Setting<Block> deepslateOreReplacement = sgDeepslateOres.add(new BlockSetting.Builder()
        .name("deepslate-ore-replacement-block")
        .description("The block model to render in place of deepslate ores.")
        .defaultValue(Blocks.BARRIER)
        .onChanged(block -> reloadChunks())
        .build()
    );

    public final Setting<List<Block>> targetDeepslateOres = sgDeepslateOres.add(new BlockListSetting.Builder()
        .name("target-deepslate-ores")
        .description("Which deepslate ore blocks to disguise.")
        .defaultValue(
            Blocks.DEEPSLATE_COAL_ORE,
            Blocks.DEEPSLATE_IRON_ORE,
            Blocks.DEEPSLATE_COPPER_ORE,
            Blocks.DEEPSLATE_GOLD_ORE,
            Blocks.DEEPSLATE_REDSTONE_ORE,
            Blocks.DEEPSLATE_EMERALD_ORE,
            Blocks.DEEPSLATE_LAPIS_ORE,
            Blocks.DEEPSLATE_DIAMOND_ORE
        )
        .onChanged(list -> reloadChunks())
        .build()
    );

    //--- NEW NETHER SECTION ---\\
    // --- Nether Settings ---
    public final Setting<Boolean> replaceNether = sgNether.add(new BoolSetting.Builder()
        .name("replace-nether")
        .description("Replaces selected Nether blocks with the Nether replacement block.")
        .defaultValue(false)
        .onChanged(v -> reloadChunks())
        .build()
    );

    public final Setting<Block> netherReplacement = sgNether.add(new BlockSetting.Builder()
        .name("nether-replacement-block")
        .description("The block model to render in place of selected Nether blocks.")
        .defaultValue(Blocks.BARRIER)
        .onChanged(block -> reloadChunks())
        .build()
    );

    public final Setting<List<Block>> targetNetherBlocks = sgNether.add(new BlockListSetting.Builder()
        .name("target-nether-blocks")
        .description("Which Nether blocks to disguise.")
        .defaultValue(
            Blocks.NETHER_GOLD_ORE,
            Blocks.NETHER_QUARTZ_ORE,
            Blocks.ANCIENT_DEBRIS,
            Blocks.GRAVEL,
            Blocks.BASALT,
            Blocks.BLACKSTONE
        )
        .onChanged(list -> reloadChunks())
        .build()
    );
    //--- END NEW NETHER SECTION ---\\

    // --- Custom Sections 1 to 4 ---
    public final List<CustomRule> customRules = new ArrayList<>();

    public BlockDisguise(Category category) {
        super(category, "block-manager", "Renders Bedrock, Ores, and More using other block textures.");

        for (int i = 1; i <= 4; i++) {
            customRules.add(new CustomRule(i));
        }
    }

    public class CustomRule {
        public final SettingGroup group;
        public final Setting<Boolean> enabled;
        public final Setting<Block> replacement;
        public final Setting<List<Block>> targets;
        public boolean expanded = false;

        public CustomRule(int index) {
            group = settings.createGroup("Custom " + index, false);

            enabled = group.add(new BoolSetting.Builder()
                .name("replace-custom-" + index)
                .description("Enables custom replacement group " + index + ".")
                .defaultValue(false)
                .onChanged(v -> reloadChunks())
                .build()
            );

            replacement = group.add(new BlockSetting.Builder()
                .name("custom-" + index + "-replacement")
                .description("Replacement block for custom group " + index + ".")
                .defaultValue(Blocks.BARRIER)
                .onChanged(block -> reloadChunks())
                .build()
            );

            targets = group.add(new BlockListSetting.Builder()
                .name("custom-" + index + "-targets")
                .description("Blocks to replace in custom group " + index + ".")
                .defaultValue()
                .onChanged(list -> reloadChunks())
                .build()
            );
        }

        public void reset() {
            enabled.set(false);
            replacement.reset();
            targets.reset();
            group.sectionExpanded = false;
            expanded = false;
        }

    }

    //--- NEW HELPER XRAY HOLE BUG ---\\
    public BlockState getReplacementState(BlockState original) {
        Block block = original.getBlock();

        if (replaceBedrock.get() && block == Blocks.BEDROCK) {
            Block rep = bedrockReplacement.get();
            return (rep != Blocks.BEDROCK && rep != Blocks.BARRIER) ? rep.getDefaultState() : null;
        }

        if (replaceOres.get() && targetOres.get().contains(block)) {
            Block rep = oreReplacement.get();
            return (!targetOres.get().contains(rep) && rep != Blocks.BARRIER) ? rep.getDefaultState() : null;
        }

        if (replaceDeepslateOres.get() && targetDeepslateOres.get().contains(block)) {
            Block rep = deepslateOreReplacement.get();
            return (!targetDeepslateOres.get().contains(rep) && rep != Blocks.BARRIER) ? rep.getDefaultState() : null;
        }

        for (CustomRule rule : customRules) {
            if (rule.enabled.get() && rule.targets.get().contains(block)) {
                Block rep = rule.replacement.get();
                return (!rule.targets.get().contains(rep) && rep != Blocks.BARRIER) ? rep.getDefaultState() : null;
            }
        }

        return null;
    }
    //--- END NEW HELPER XRAY HOLE BUG ---\\
    public boolean isDisguisedAsAir(BlockState state) {
        BlockState rep = getReplacementState(state);
        return rep != null && rep.isAir();
    }
    //--- END P2 - HELPER FOR UNDER TREE STUMP BLOCK ---\\

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WVerticalList container = theme.verticalList();

        // --- Profiles Section (Above Reset Divider) --- \\
        WSection profilesSection = container.add(theme.section("Profiles", profilesExpanded)).expandX().padTop(3.75).widget(); // ABOVE THE PROFILE SECTION BAR & BELOW THE INSIDE SECTION  .padTop(3.75) BELOW THE DIVIDER ABOVE PROFILE DROPDOWN BAR
        profilesSection.action = () -> profilesExpanded = profilesSection.isExpanded();

        WTable profileTable = profilesSection.add(theme.table()).expandX().padTop(10).padBottom(14).widget(); //<-- INSIDE THE PROFILE SECTION <-----.padTop(10).padBottom(8.5) if line 364 is 12

        // Row 1: Profile Name + Save
        profileTable.add(theme.label("Name:"));  //goes around button rows - even between them
        WTextBox nameBox = profileTable.add(theme.textBox(selectedProfile)).minWidth(140).expandX().padTop(6).widget();
        WButton saveBtn = profileTable.add(theme.button("Save")).padTop(6).widget();
        saveBtn.action = () -> {
            saveProfile(nameBox.get());
            refreshGuiAndChunks();
        };
        profileTable.row();

        // Row 2: Saved Profiles Dropdown + Load & Delete
        List<String> profiles = getProfileNames();
        if (profiles.isEmpty()) profiles.add("None");
        String initial = profiles.contains(selectedProfile) ? selectedProfile : profiles.get(0);

        profileTable.add(theme.label("Saved:"));
        WDropdown<String> dropdown = profileTable.add(theme.dropdown(profiles.toArray(new String[0]), initial)).expandX().widget();

        WHorizontalList btnList = profileTable.add(theme.horizontalList()).widget();
        WButton loadBtn = btnList.add(theme.button("Load")).widget();
        loadBtn.action = () -> {
            String picked = dropdown.get();
            if (!"None".equals(picked)) loadProfile(picked);
        };

        WButton deleteBtn = btnList.add(theme.button("Delete")).widget();
        deleteBtn.action = () -> {
            String picked = dropdown.get();
            if (!"None".equals(picked)) {
                deleteProfile(picked);
                refreshGuiAndChunks();
            }
        };
        profileTable.cells.get(profileTable.cells.size() - 1).padBottom(0); //below the profile button rows even between them <--.padBottom(12) affects line 329 .padTop(10).padBottom(8.5) if padded here

        // --- Divider above Reset Section --- \\
        container.add(theme.horizontalSeparator()).expandX().padTop(2.75).padBottom(3.5);

        // --- Collapsible Reset Section --- \\
        WSection resetSection = container.add(theme.section("Reset", resetExpanded)).expandX().widget();
        resetSection.action = () -> resetExpanded = resetSection.isExpanded();

        //--- Row 1: Bedrock, Ores, Deepslate ---\\
        WHorizontalList row1 = resetSection.add(theme.horizontalList()).padTop(14).padBottom(3.75).widget(); // around 1st reset row

        WButton resetBedrock = row1.add(theme.button("Reset Bedrock")).widget();
        resetBedrock.action = () -> {
            replaceBedrock.set(false);
            bedrockReplacement.reset();
            refreshGuiAndChunks();
        };

        WButton resetOres = row1.add(theme.button("Reset Ores")).widget();
        resetOres.action = () -> {
            replaceOres.set(false);
            oreReplacement.reset();
            targetOres.reset();
            refreshGuiAndChunks();
        };

        WButton resetDeepslate = row1.add(theme.button("Reset Deepslate")).widget();
        resetDeepslate.action = () -> {
            replaceDeepslateOres.set(false);
            deepslateOreReplacement.reset();
            targetDeepslateOres.reset();
            refreshGuiAndChunks();
        };

        //--- New Nether Buttons ---\\
        WButton resetNether = row1.add(theme.button("Reset Nether")).widget();
        resetNether.action = () -> {
            replaceNether.set(false);
            netherReplacement.reset();
            targetNetherBlocks.reset();
            refreshGuiAndChunks();
        };
        //--- End New Nether Buttons ---\\

        //--- Row 2: Separate Reset Custom 1-4 buttons ---\\
        WHorizontalList row2 = resetSection.add(theme.horizontalList()).padBottom(14).widget(); // around 2nd reset row

        for (int i = 0; i < customRules.size(); i++) {
            final int index = i;
            WButton resetCustomBtn = row2.add(theme.button("Reset Custom " + (i + 1))).widget();
            resetCustomBtn.action = () -> {
                customRules.get(index).reset();
                refreshGuiAndChunks();
            };
        }

        // --- Divider between Reset and Bind --- \\
        container.add(theme.horizontalSeparator()).expandX().padTop(2.5).padBottom(3.75);

        return container;
    }

    @Override
    public void onActivate() {
        reloadChunks();
    }

    @Override
    public void onDeactivate() {
        reloadChunks();
    }

    private void refreshGuiAndChunks() {
        reloadChunks();
        mc.execute(() -> {
            if (mc.currentScreen instanceof WidgetScreen screen) {
                screen.reload();
            }
        });
    }

    // --- Save & Restore Collapse States Across Restarts --- \\
    @Override
    public NbtCompound toTag() {
        NbtCompound tag = super.toTag();
        tag.putBoolean("bedrockExpanded", bedrockExpanded);
        tag.putBoolean("oresExpanded", oresExpanded);
        tag.putBoolean("deepslateOresExpanded", deepslateOresExpanded);
        tag.putBoolean("netherExpanded", netherExpanded);
        tag.putBoolean("profilesExpanded", profilesExpanded);
        tag.putBoolean("resetExpanded", resetExpanded);
        tag.putBoolean("bindExpanded", bindExpanded);
        tag.putString("selectedProfile", selectedProfile);
        for (int i = 0; i < customRules.size(); i++) {
            tag.putBoolean("customExpanded_" + i, customRules.get(i).expanded);
        }
        return tag;
    }

    @Override
    public Module fromTag(NbtCompound tag) {
        if (tag.contains("bedrockExpanded")) bedrockExpanded = tag.getBoolean("bedrockExpanded");
        if (tag.contains("oresExpanded")) oresExpanded = tag.getBoolean("oresExpanded");
        if (tag.contains("deepslateOresExpanded")) deepslateOresExpanded = tag.getBoolean("deepslateOresExpanded");
        if (tag.contains("netherExpanded")) netherExpanded = tag.getBoolean("netherExpanded");
        if (tag.contains("profilesExpanded")) profilesExpanded = tag.getBoolean("profilesExpanded");
        if (tag.contains("resetExpanded")) resetExpanded = tag.getBoolean("resetExpanded");
        if (tag.contains("bindExpanded")) bindExpanded = tag.getBoolean("bindExpanded");
        if (tag.contains("selectedProfile")) selectedProfile = tag.getString("selectedProfile");
        for (int i = 0; i < customRules.size(); i++) {
            String key = "customExpanded_" + i;
            if (tag.contains(key)) {
                customRules.get(i).expanded = tag.getBoolean(key);
                customRules.get(i).group.sectionExpanded = customRules.get(i).expanded;
            }
        }
        return super.fromTag(tag);
    }

    private void reloadChunks() {
        if (mc.worldRenderer != null) {
            mc.worldRenderer.reload();
        }
    }
}
