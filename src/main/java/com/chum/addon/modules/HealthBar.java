package com.chum.addon.modules;

import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.*;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.NametagUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3d;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Decompiled from Chun_beta_2_4_4_flat_healthbar.jar (com/example/addon/modules/HealthBar.class)
 * with Vineflower 1.11.1, then remapped from intermediary to Yarn names (Minecraft 1.21.4)
 * and cleaned up. Logic is unchanged.
 */
public class HealthBar extends Module {

    private final Settings customSettings = new Settings();

    private final SettingGroup sgGeneral = customSettings.getDefaultGroup();
    private final SettingGroup sgScale = customSettings.createGroup("Scale");
    private final SettingGroup sgText = customSettings.createGroup("Text");
    private final SettingGroup sgReset = customSettings.createGroup("Reset");

    public boolean bindSectionExpanded = true; // or false if you want it collapsed by default

    //--- PROFILE SAVE / LOAD / DELETE ---\\
    private final Map<String, NbtCompound> savedProfiles = new LinkedHashMap<>();
    private String selectedProfile = "";
    private boolean profilesSectionExpanded = true;

    private final Setting<Set<EntityType<?>>> entities = sgGeneral.add(new EntityTypeListSetting.Builder()
        .name("entities")
        .description("Entities to render health bars above.")
        .onlyAttackable()
        .defaultValue(getDefaultLivingEntities())
        .build()
    );

    private static Set<EntityType<?>> getDefaultLivingEntities() {
        Set<EntityType<?>> defaults = new HashSet<>();
        for (EntityType<?> type : Registries.ENTITY_TYPE) {
            // Excludes non-living entities (arrows, items, boats, minecarts) while keeping players & all mobs
            if (type.getSpawnGroup() != SpawnGroup.MISC || type == EntityType.PLAYER) {
                defaults.add(type);
            }
        }
        return defaults;
    }

    private final Setting<Double> range = sgGeneral.add(new DoubleSetting.Builder()
        .name("range")
        .description("How far away to render health bars.")
        .defaultValue(42.0)  //---- default = 16  //-- use 42.0
        .min(1.0)  //--- default = 1.0
        .sliderMax(128.0)  //-- default = 64.0
        .build()
    );

    private final Setting<Boolean> ignoreSelf = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-self")
        .description("Don't render a health bar above yourself.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> healthColor = sgGeneral.add(new ColorSetting.Builder()
        .name("health-color")
        .description("Color of the remaining health.")
        .defaultValue(new SettingColor(0, 255, 0, 255))
        .build()
    );

    private final Setting<SettingColor> backgroundColor = sgGeneral.add(new ColorSetting.Builder()
        .name("background-color")
        .description("Color of the background bar (missing health).")
        .defaultValue(new SettingColor(228, 17, 17, 150))  //--- default = 50,50,50,150 //use 228,17,17,150 for more = 255,0,0,150(255)
        .build()
    );

    /**
     * ADDED DIVIDER HERE -==========================
     */

//--- NEW OVERALL SCALE CONTROL --\\
    private final Setting<Double> overallScale = sgScale.add(new DoubleSetting.Builder()
        .name("overall-scale")
        .description("Master scale for the health bar, border, HP text, and name all together.")
        .defaultValue(1.0)
        .min(0.2)
        .sliderMax(3.0)
        .build()
    );
//--- END NEW OVERALL SCALE CONTROL --\\

    private final Setting<Double> barScale = sgScale.add(new DoubleSetting.Builder()
        .name("bar-scale")
        .description("Master scale multiplier for the entire health bar.")
        .defaultValue(1.0)  //--- default = 1.0
        .min(0.797)  //--- default = 0.2 //--- use = 0.797
        .sliderMax(3.0)  //<---> troll setting lol (my default test setting)
        .build()
    );

    private final Setting<Double> barWidth = sgScale.add(new DoubleSetting.Builder()
        .name("bar-width")
        .description("Width of the health bar.")
        .defaultValue(0.8)  //--- default = 0.8
        .min(0.44)  //--- default = 0.1 //--- use = 0.44
        .sliderMax(2.5)  //<---> troll setting lol (my default test setting)
        .build()
    );

    private final Setting<Double> barHeight = sgScale.add(new DoubleSetting.Builder()
        .name("bar-height")
        .description("Height of the health bar.")
        .defaultValue(0.15)  //--- default = 0.15
        .min(0.067)  //--- default = 0.02 //-- use 0.067
        .sliderMax(0.6)  //<---> troll setting lol (my default test setting)
        .build()
    );

    /**
     * ADDED DIVIDER HERE -==========================
     */

    private final Setting<SettingColor> borderColor = sgGeneral.add(new ColorSetting.Builder()
        .name("border-color")
        .description("Color of the health bar border.")
        .defaultValue(new SettingColor(0, 0, 0, 255))
        .build()
    );

    private final Setting<Double> borderThickness = sgScale.add(new DoubleSetting.Builder()
        .name("border-thickness")
        .description("Thickness of the border around the health bar.")
        .defaultValue(0.04)  //--- default = 0.04
        .min(0.008)  //--- default = 0.0 //-- use = 0.008
        .sliderMax(0.25)  //<---> troll setting lol (my default test setting)
        .build()
    );

    private final Setting<SettingColor> outlineColor = sgGeneral.add(new ColorSetting.Builder()
        .name("outline-color")
        .description("Color of the inner and outer outlines around the border.")
        .defaultValue(new SettingColor(80, 80, 125, 255))  //-- default = 0,0,0,255
        .build()
    );

    private final Setting<Double> outlineThickness = sgScale.add(new DoubleSetting.Builder()
        .name("outline-thickness")
        .description("Thickness of the inner and outer outlines.")
        .defaultValue(0.015)  //--- default = 0.015
        .min(0.008)  //--- default = 0.0 //-- use = 0.008
        .sliderMax(0.15)  //<---> troll setting lol (my default test setting)
        .build()
    );

    /**
     * ADDED DIVIDER HERE -==========================
     */

    private final Setting<Boolean> showNumbers = sgText.add(new BoolSetting.Builder()
        .name("show-numbers")
        .description("Show health as numbers, e.g. 8 / 10.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> textScale = sgText.add(new DoubleSetting.Builder()
        .name("hp-text-scale")
        .description("Size of the health numbers.")
        .defaultValue(0.977)  //--- default = 1.0 //---tried 0.935 //--use 0.977
        .min(0.3)  //--- default = 0.3
        .sliderMax(3.0)  //--- default = 3.0
        .build()
    );

    private final Setting<SettingColor> textColor = sgGeneral.add(new ColorSetting.Builder()
        .name("hp-text-color")
        .description("Color of the health numbers.")
        .defaultValue(new SettingColor(255, 255, 255, 255))
        .build()
    );

    private final Setting<Double> textThickness = sgText.add(new DoubleSetting.Builder()
        .name("hp-text-thickness")
        .description("Makes the health numbers thicker/bolder.")
        .defaultValue(0.658)  //-- default = 0.0
        .min(0.0)
        .sliderMax(1.159)  //--- default = 2.0 //--tried 0.82  //---use 1.3// make it = 1.159
        .build()
    );

    private final Setting<Boolean> showName = sgText.add(new BoolSetting.Builder()
        .name("show-name")
        .description("Displays the entity's name above the health bar.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> nameScale = sgText.add(new DoubleSetting.Builder()
        .name("name-scale")
        .description("Scale of the entity name text.")
        .defaultValue(1.5)  //--- default = 1.0
        .min(0.782)  //--- default = 0.0
        .sliderMax(3.0)
        .build()
    );

    private final Setting<SettingColor> nameColor = sgGeneral.add(new ColorSetting.Builder()
        .name("name-color")
        .description("Color of the entity name text.")
        .defaultValue(new SettingColor(255, 255, 255, 255))
        .build()
    );

    private final Setting<Double> nameThickness = sgText.add(new DoubleSetting.Builder()
        .name("name-thickness")
        .description("Makes the entity name text thicker/bolder.")
        .defaultValue(0.625)  //--- default = 0.0  //-- tried 0.923 //use= 0.625
        .min(0.0)  //--- default = 0.0
        .sliderMax(1.1)  //--- default = 2.0
        .build()
    );

    /**
     * END OF SETTINGS -==========================
     */

    private final Vector3d textPos = new Vector3d();

    public HealthBar(Category category) {
        super(category, "HealthBar", "A HealthBar above mob Heads.");
    }

    private boolean shouldRender(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return false;
        if (!entities.get().contains(entity.getType())) return false;
        if (ignoreSelf.get() && living == mc.player) return false;
        if (mc.player.distanceTo(living) > range.get()) return false;
        return living.isAlive();
    }
    //--- ADDS 2 RESET BUTTONS COLOR & ALL ---\\

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WVerticalList root = theme.verticalList();

// 1. General section
        Settings generalOnly = new Settings();
        generalOnly.groups.add(sgGeneral);
        var generalCell = root.add((WContainer) theme.settings(generalOnly)).expandX();
        setupSectionPadding(root, generalCell, 3, 3, 10, 12);

// Divider between General and Scale
        root.add(theme.horizontalSeparator()).expandX().padVertical(0);

// 2. Scale section
        Settings scaleOnly = new Settings();
        scaleOnly.groups.add(sgScale);
        var scaleCell = root.add((WContainer) theme.settings(scaleOnly)).expandX();
        setupSectionPadding(root, scaleCell, 3, 3, 9, 12);

// Divider between Scale and Text
        root.add(theme.horizontalSeparator()).expandX().padVertical(0);

// 3. Text section
        Settings textOnly = new Settings();
        textOnly.groups.add(sgText);
        var textCell = root.add((WContainer) theme.settings(textOnly)).expandX();
        setupSectionPadding(root, textCell, 4.5, 5, 9, 14);

// Divider between Text and Reset Colors / Reset All
        root.add(theme.horizontalSeparator()).expandX().padVertical(0);
//-- END NEW SECTIONS SETUP ---\\

// 4. Reset section
        WSection resetSec = root.add(theme.section("Reset", sgReset.sectionExpanded)).expandX().padTop(4.5).padBottom(5).widget();  //.padVertical(6.5).widget();  //<--- ?? INSIDE PROFILE SECTION BOTTOM/ TOP = ABOVE THE PROFILE SECTION
        resetSec.action = () -> sgReset.sectionExpanded = resetSec.isExpanded();

// Change `root.add(...)` on line 326 to `resetSec.add(...)` so the two buttons sit inside the Reset section:
        WHorizontalList row = resetSec.add(theme.horizontalList()).expandX().padVertical(14.5).widget();  //<-- INSIDE THE PROFILE SECTION ---\\ ONLY EFFECTED WITHIN SECTION WHEN OPENED

//--- ADDS 2 RESET BUTTONS COLOR & ALL ---\\
        // Resets COLORS ONLY
        WButton resetColors = row.add(theme.button("Reset Colors")).expandX().widget();
        resetColors.action = () -> {
            for (var group : settings) {
                for (Setting<?> setting : group) {
                    if (setting instanceof ColorSetting) {
                        setting.reset();
                    }
                }
            }

            if (mc.currentScreen instanceof meteordevelopment.meteorclient.gui.WidgetScreen screen) {
                mc.execute(screen::reload);
            }
        };

        // Resets EVERYTHING EXCEPT COLORS
        WButton resetAll = row.add(theme.button("Reset All")).expandX().widget();
        resetAll.action = () -> {
            for (var group : settings) {
                for (Setting<?> setting : group) {
                    if (!(setting instanceof ColorSetting)) {
                        setting.reset();
                    }
                }
            }

            if (mc.currentScreen instanceof meteordevelopment.meteorclient.gui.WidgetScreen screen) {
                mc.execute(screen::reload);
            }
        };
//--- END ADDS 2 RESET BUTTONS COLOR & ALL ---\\

        root.add(theme.horizontalSeparator()).expandX().padTop(0); //-- ADDS A DIVIDER BETWEEN & PROFILES

        //--- PROFILE SAVE / LOAD / DELETE ---\\
        WSection profilesSection = root.add(theme.section("Profiles", profilesSectionExpanded)).expandX().padTop(5).padBottom(-1).widget();  //<--- ?? INSIDE PROFILE SECTION BOTTOM/ TOP = ABOVE THE PROFILE SECTION
        profilesSection.action = () -> profilesSectionExpanded = profilesSection.isExpanded();
        WVerticalList profileContent = profilesSection.add(theme.verticalList()).expandX().padVertical(14.5).widget();  //<-- INSIDE THE PROFILE SECTION ---\\ ONLY EFFECTED WITHIN SECTION WHEN OPENED

        WTable profileTable = profileContent.add(theme.table()).expandX().widget();

        // Row 1: Profile name input + Save button
        profileTable.add(theme.label("Name:"));
        WTextBox nameBox = profileTable.add(theme.textBox(selectedProfile, "Profile name")).expandX().widget();
        WButton saveBtn = profileTable.add(theme.button("Save")).widget();
        profileTable.row();

        saveBtn.action = () -> {
            String name = nameBox.get().trim();
            if (name.isEmpty()) return;

            NbtCompound snapshot = new NbtCompound();
            for (var group : settings) {
                for (Setting<?> setting : group) {
                    snapshot.put(setting.name, setting.toTag());
                }
            }
            savedProfiles.put(name, snapshot);
            selectedProfile = name;

            if (mc.currentScreen instanceof meteordevelopment.meteorclient.gui.WidgetScreen screen) {
                mc.execute(screen::reload);
            }
        };

        // Row 2: Profile selector dropdown + Load + Delete buttons
        profileTable.add(theme.label("Saved:"));
        String[] options = savedProfiles.isEmpty()
            ? new String[]{"No profiles"}
            : savedProfiles.keySet().toArray(new String[0]);

        if (!savedProfiles.containsKey(selectedProfile)) {
            selectedProfile = options[0];
        }

        WDropdown<String> dropdown = profileTable.add(theme.dropdown(options, selectedProfile)).expandX().widget();
        dropdown.action = () -> selectedProfile = dropdown.get();

        WHorizontalList actionBtns = profileTable.add(theme.horizontalList()).widget();

        WButton loadBtn = actionBtns.add(theme.button("Load")).widget();
        loadBtn.action = () -> {
            NbtCompound snapshot = savedProfiles.get(selectedProfile);
            if (snapshot == null) return;

            for (var group : settings) {
                for (Setting<?> setting : group) {
                    if (snapshot.contains(setting.name)) {
                        setting.fromTag(snapshot.getCompound(setting.name));
                    }
                }
            }

            if (mc.currentScreen instanceof meteordevelopment.meteorclient.gui.WidgetScreen screen) {
                mc.execute(screen::reload);
            }
        };

        WButton deleteBtn = actionBtns.add(theme.button("Delete")).widget();
        deleteBtn.action = () -> {

            if (savedProfiles.remove(selectedProfile) != null) {
                selectedProfile = savedProfiles.isEmpty() ? "" : savedProfiles.keySet().iterator().next();
                if (mc.currentScreen instanceof meteordevelopment.meteorclient.gui.WidgetScreen screen) {
                    mc.execute(screen::reload);
                }
            }
        };

        root.add(theme.horizontalSeparator()).expandX().padVertical(5.7); //-- ADDS A DIVIDER JUST ABOVE THE BIND SECTION ---\\

        mc.execute(() -> {
            WWidget top = root;
            while (top.parent != null) top = top.parent;

            if (top instanceof WContainer screenContainer) {
                WSection firstSection = findFirstSection(screenContainer);
                if (firstSection != null && firstSection.parent instanceof WContainer settingsBox && settingsBox.cells.size() >= 3) {
                    var div1 = settingsBox.add(theme.horizontalSeparator()).expandX().padVertical(0);
                    settingsBox.cells.remove(div1);
                    settingsBox.cells.add(1, div1);

                    var div2 = settingsBox.add(theme.horizontalSeparator()).expandX().padVertical(0);
                    settingsBox.cells.remove(div2);
                    settingsBox.cells.add(3, div2);

                    settingsBox.invalidate();
                    screenContainer.invalidate();
                }
            }
        });
        return root;
    }

    private WSection findFirstSection(WContainer container) {
        for (var cell : container.cells) {
            if (cell.widget() instanceof WSection section) return section;
            if (cell.widget() instanceof WContainer child) {
                WSection found = findFirstSection(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void setupSectionPadding(WContainer root, Cell<?> cell, double closedTop, double closedBottom, double openTop, double openBottom) {
        WSection section = null;
        if (cell.widget() instanceof WContainer container) {
            for (var child : container.cells) {
                if (child.widget() instanceof WSection s) {
                    section = s;
                    break;
                }
            }
        }

        if (section == null) {
            cell.padTop(closedTop).padBottom(closedBottom);
            return;
        }

        // 1. Put openTop INSIDE the section (between the header and the first setting!)
        for (var innerCell : section.cells) {
            if (innerCell != section.cells.get(0)) {
                innerCell.padTop(openTop);
            }
        }

        // 2. Keep top outside spacing locked to closedTop, and swap bottom spacing cleanly
        cell.padTop(closedTop).padBottom(section.isExpanded() ? openBottom : closedBottom);

        WSection finalSection = section;
        Runnable oldAction = section.action;
        section.action = () -> {
            if (oldAction != null) oldAction.run();
            cell.padTop(closedTop).padBottom(finalSection.isExpanded() ? openBottom : closedBottom);
            root.invalidate();
        };
    }

    //--- NEW TO/FROM TAGS FOR THE DIVIDERS ---\\
    @Override
    public NbtCompound toTag() {

        NbtCompound tag = super.toTag();
        tag.putBoolean("profilesSectionExpanded", profilesSectionExpanded);
        tag.putBoolean("generalExpanded", sgGeneral.sectionExpanded);  //--- TYPE IT LIKE THIS TO SAVE SECTION SETTING OPEN/COLLAPSED
        tag.putBoolean("scaleExpanded", sgScale.sectionExpanded);
        tag.putBoolean("textExpanded", sgText.sectionExpanded);
        tag.putString("selectedProfile", selectedProfile);
        tag.putBoolean("resetExpanded", sgReset.sectionExpanded);
        tag.putBoolean("bindSectionExpanded", bindSectionExpanded);
        tag.put("customSettings", customSettings.toTag());

        NbtCompound profilesTag = new NbtCompound();
        for (Map.Entry<String, NbtCompound> entry : savedProfiles.entrySet()) {
            profilesTag.put(entry.getKey(), entry.getValue().copy());
        }
        tag.put("savedProfiles", profilesTag);
        return tag;
    }

    @Override
    public Module fromTag(NbtCompound tag) {
        super.fromTag(tag);
        if (tag.contains("profilesSectionExpanded")) profilesSectionExpanded = tag.getBoolean("profilesSectionExpanded");
        if (tag.contains("generalExpanded")) sgGeneral.sectionExpanded = tag.getBoolean("generalExpanded");
        if (tag.contains("scaleExpanded")) sgScale.sectionExpanded = tag.getBoolean("scaleExpanded");  //-- TYPE IT LIKE THIS TO SAVE SECTION SETTING OPEN/COLLAPSED
        if (tag.contains("resetExpanded")) sgReset.sectionExpanded = tag.getBoolean("resetExpanded");
        if (tag.contains("bindSectionExpanded")) bindSectionExpanded = tag.getBoolean("bindSectionExpanded");
        if (tag.contains("selectedProfile")) selectedProfile = tag.getString("selectedProfile");
        if (tag.contains("customSettings")) customSettings.fromTag(tag.getCompound("customSettings"));

        savedProfiles.clear();
        if (tag.contains("savedProfiles")) {
            NbtCompound profilesTag = tag.getCompound("savedProfiles");
            for (String key : profilesTag.getKeys()) {
                savedProfiles.put(key, profilesTag.getCompound(key).copy());
            }
        }
        return this;
    }
//--- END NEW TO/FROM TAGS FOR DIVIDERS ---\\
//--- END NEW SAVE/LOAD FEATURE ---\\

    // ---- The bar: a flat quad in the world, turned to face the camera's yaw ----\\
    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null) return;

        for (Entity entity : mc.world.getEntities()) {
            if (shouldRender(entity)) renderHealthBar(event, (LivingEntity) entity);
        }
    }

    // ---- The bar: a flat quad in the world, turned to face the camera's yaw ----\\
    private void renderHealthBar(Render3DEvent event, LivingEntity entity) {
        double x = MathHelper.lerp(event.tickDelta, entity.prevX, entity.getX());
        double y = MathHelper.lerp(event.tickDelta, entity.prevY, entity.getY());
        double z = MathHelper.lerp(event.tickDelta, entity.prevZ, entity.getZ());
//--- MOVES THE HEALTH BAR UP --- DEFAULT = 0.42 ---\\
        double barY = y + entity.getBoundingBox().getLengthY() + 0.38;

        float health = entity.getHealth();
        float maxHealth = entity.getMaxHealth();
        float healthFraction = MathHelper.clamp(health / maxHealth, 0.0F, 1.0F);

        double yaw = Math.toRadians(mc.gameRenderer.getCamera().getYaw());

//--- NEW ADDS AN OVERALL SLIDER ---\\
        double scale = barScale.get() * overallScale.get(); // adds a scale slider & overall slider
//--- NEW ADDS AN OVERALL SLIDER ---\\

//--- MAKES THE BAR LONGER --- DEFAULT = 0.7 ---\\
        double halfWidth = barWidth.get() * scale;  //--- add * scale for a scale slider

        double offsetX = Math.cos(yaw) * halfWidth;
        double offsetZ = Math.sin(yaw) * halfWidth;
        double x1 = x - offsetX;
        double z1 = z - offsetZ;
        double x2 = x + offsetX;
        double z2 = z + offsetZ;

        double healthX = x2 + (x1 - x2) * healthFraction;  //<-- switches sides (x2 - x1 = starts on left) (x1 - x2 = starts on right)
        double healthZ = z2 + (z1 - z2) * healthFraction;  //<-- change z&x frm 1 to 2 to make it stay in bounds

//--- MAKES THE BAR TALLER --- DEFAULT = 0.12 ---\\
//        double barH = 0.15;  //-- static scale size
        double barH = barHeight.get() * scale;  //-- add * scale for a slider
        double bThick = borderThickness.get() * scale;  //---add * scale; to scale it
        double oThick = outlineThickness.get() * scale;

        if (bThick > 0.0 || oThick > 0.0) {
            double oOffX = Math.cos(yaw) * oThick;
            double oOffZ = Math.sin(yaw) * oThick;
            double bOffX = Math.cos(yaw) * bThick;
            double bOffZ = Math.sin(yaw) * bThick;

            // 1. INNER OUTLINE (hugs the bar flush with zero nudge gap)
            if (oThick > 0.0) {
                event.renderer.sideVertical(x1 - oOffX, barY + barH, z1 - oOffZ, x2 + oOffX, barY + barH + oThick, z2 + oOffZ, outlineColor.get(), outlineColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(x1 - oOffX, barY - oThick, z1 - oOffZ, x2 + oOffX, barY, z2 + oOffZ, outlineColor.get(), outlineColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(x1 - oOffX, barY, z1 - oOffZ, x1, barY + barH, z1, outlineColor.get(), outlineColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(x2, barY, z2, x2 + oOffX, barY + barH, z2 + oOffZ, outlineColor.get(), outlineColor.get(), ShapeMode.Sides);
            }

            // 2. MAIN COLORED BORDER (wraps outside the inner outline)
            double mx1 = x1 - oOffX;
            double mz1 = z1 - oOffZ;
            double mx2 = x2 + oOffX;
            double mz2 = z2 + oOffZ;
            double my1 = barY - oThick;
            double my2 = barY + barH + oThick;

            if (bThick > 0.0) {
                event.renderer.sideVertical(mx1 - bOffX, my2, mz1 - bOffZ, mx2 + bOffX, my2 + bThick, mz2 + bOffZ, borderColor.get(), borderColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(mx1 - bOffX, my1 - bThick, mz1 - bOffZ, mx2 + bOffX, my1, mz2 + bOffZ, borderColor.get(), borderColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(mx1 - bOffX, my1, mz1 - bOffZ, mx1, my2, mz1, borderColor.get(), borderColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(mx2, my1, mz2, mx2 + bOffX, my2, mz2 + bOffZ, borderColor.get(), borderColor.get(), ShapeMode.Sides);
            }

            // 3. OUTER OUTLINE (wraps outside the main colored border)
            if (oThick > 0.0 && bThick > 0.0) {
                double ox1 = mx1 - bOffX;
                double oz1 = mz1 - bOffZ;
                double ox2 = mx2 + bOffX;
                double oz2 = mz2 + bOffZ;
                double oy1 = my1 - bThick;
                double oy2 = my2 + bThick;

                event.renderer.sideVertical(ox1 - oOffX, oy2, oz1 - oOffZ, ox2 + oOffX, oy2 + oThick, oz2 + oOffZ, outlineColor.get(), outlineColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(ox1 - oOffX, oy1 - oThick, oz1 - oOffZ, ox2 + oOffX, oy1, oz2 + oOffZ, outlineColor.get(), outlineColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(ox1 - oOffX, oy1, oz1 - oOffZ, ox1, oy2, oz1, outlineColor.get(), outlineColor.get(), ShapeMode.Sides);
                event.renderer.sideVertical(ox2, oy1, oz2, ox2 + oOffX, oy2, oz2 + oOffZ, outlineColor.get(), outlineColor.get(), ShapeMode.Sides);
            }
        }

//--- NEW SETUP TO KEEP BOTH BARS ON SAME PLANE INSTEAD OF 2 SEPARATE ONES ---\\
        // Right side (damaged portion): from x1 to healthX
        if (healthFraction < 1.0F) {
            event.renderer.sideVertical(
                x1, barY, z1,
                healthX, barY + barH, healthZ,
                backgroundColor.get(), backgroundColor.get(), ShapeMode.Sides
            );
        }

// Left side (remaining health): from healthX to x2
        if (healthFraction > 0.0F) {
            event.renderer.sideVertical(
                healthX, barY, healthZ,
                x2, barY + barH, z2,
                healthColor.get(), healthColor.get(), ShapeMode.Sides
            );
        }
    }
//--- END NEW SETUP TO KEEP BOTH BARS ON SAME PLANE INSTEAD OF 2 SEPARATE ONES ---\\

    // ---- The numbers: 2D text drawn on screen, centered inside the bar ----\\
    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if ((!showNumbers.get() && !showName.get()) || mc.world == null || mc.player == null) return;

        TextRenderer text = TextRenderer.get();
        var camPos = mc.gameRenderer.getCamera().getPos();
        double totalBarScale = barScale.get() * overallScale.get();

        for (Entity entity : mc.world.getEntities()) {
            if (!shouldRender(entity)) continue;
            LivingEntity le = (LivingEntity) entity;

            double x = MathHelper.lerp(event.tickDelta, le.prevX, le.getX());
            double y = MathHelper.lerp(event.tickDelta, le.prevY, le.getY());
            double z = MathHelper.lerp(event.tickDelta, le.prevZ, le.getZ());

            // 1. HEALTH NUMBERS (centered inside the bar)
            if (showNumbers.get()) {

//--------------------------------------------------- MOVES THE TEXT UP -+-  ??? ?? ??? ---\\
                // Vertical center of the bar: bar offset (0.42) + half the bar height (0.12 / 2)
                double currentBarH = barHeight.get() * totalBarScale;
                textPos.set(x, y + le.getBoundingBox().getLengthY() + 0.38 + (currentBarH / 2.0), z);

                double dist = textPos.distance(camPos.x, camPos.y, camPos.z);
                double lockedScale = (textScale.get() * overallScale.get() * 6.0) / Math.max(dist, 0.25);

                //--- NEW OVERALL SCALE SLIDER ---\\
                if (NametagUtils.to2D(textPos, lockedScale, false)) {  //<-- adds a scale slider & overall slider
                    //--- NEW OVERALL SCALE SLIDER ---\\

                    String label = fmt(le.getHealth()) + " / " + fmt(le.getMaxHealth());

                    NametagUtils.begin(textPos, event.drawContext);
                    text.beginBig();
                    double w = text.getWidth(label, true);

//------------------------------ MOVES TEXT LEFT OR RIGHT ---------- MOVES TEXT UP OR DOWN ---  DEFAULT FOR BOTH = 2.0---\\
                    renderThickText(text, label, -w / 2.0, -text.getHeight(true) / 2.0, textColor.get(), textThickness.get());
                    text.end();
                    NametagUtils.end(event.drawContext);
                }
            }

            // 2. ENTITY NAME (above the top border of the health bar)
            if (showName.get()) {
                double topOfBorder = y + le.getBoundingBox().getLengthY() + 0.38
                    + ((barHeight.get() + borderThickness.get() + (outlineThickness.get() * 2.0)) * totalBarScale);
                textPos.set(x, topOfBorder + (0.06 * overallScale.get()), z);

                double dist = textPos.distance(camPos.x, camPos.y, camPos.z);
                double lockedNameScale = (nameScale.get() * overallScale.get() * 6.0) / Math.max(dist, 0.25);

                if (NametagUtils.to2D(textPos, lockedNameScale, false)) {

                    String name = le.getName().getString();

                    NametagUtils.begin(textPos, event.drawContext);
                    text.beginBig();
                    double w = text.getWidth(name, true);

                    // Renders bottom-aligned right above the top border
                    renderThickText(text, name, -w / 2.0, -text.getHeight(true), nameColor.get(), nameThickness.get());
                    text.end();
                    NametagUtils.end(event.drawContext);
                }
            }
        }
    }

    /** Draws text with sub-pixel multi-pass offsets to simulate bold/thick font weight. */
    private static void renderThickText(TextRenderer text, String str, double x, double y, SettingColor color, double thickness) {
        if (thickness <= 0.0) {
            text.render(str, x, y, color, true);
            return;
        }

        // Draw shadow pass first at center so drop shadow doesn't double up
        text.render(str, x, y, color, true);

        // Ring of sub-pixel passes around (x, y) without shadow
        int steps = thickness > 1.0 ? 8 : 4;
        for (int i = 0; i < steps; i++) {
            double angle = (2.0 * Math.PI * i) / steps;
            double ox = Math.cos(angle) * thickness;
            double oy = Math.sin(angle) * thickness;
            text.render(str, x + ox, y + oy, color, false);
        }
    }

    /** Rounds to one decimal; drops ".0" for whole numbers (e.g. 20.0 -> "20", 7.5 -> "7.5"). */
    private static String fmt(float v) {
        float r = Math.round(v * 10.0f) / 10.0f;
        return r == Math.floor(r) ? String.valueOf((int) r) : String.valueOf(r);
    }
}
