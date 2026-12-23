# Chum Addon

A custom [Meteor Client](https://meteorclient.com) addon built for Minecraft **1.21.4**.

## ✨ Features

### New in v0.3.0
* **HealthBar**: Displays health indicators cleanly on screen.
* **FloorMaster**: Automates floor placement and management.
* **NoUnsecureToast**: Suppresses annoying unsecure chat warning toasts.
* **Module Profiles**: Full profile support (Save, Load, and Delete) added directly to main modules for quick config switching.
* **Complete GUI Makeover**: Overhauled layout, styling, and responsiveness across all Chum-dev menus.

### Existing Modules
* **AutoCampfire**: A way to continually cook food automatically.
* **BetterTracers**: A highly configurable group-based tracers module.
* **BlockDisguise**: Renders Bedrock, Ores, and more using other block textures.
* **SlowWalkSneak**: Slows down your walking and sneaking speed.
* **WallMiner**: Digs a selectable 7x7 grid layout in front of you as you walk.
* **WallTrail**: Builds a customizable 7x7 wall behind you as you walk.
* **XCarry**: Allows you to store items in your crafting inventory after closing it.

### HUD Elements
* **ClockHud**: A clock just like you can craft in-game with a custom scale.

## 🎥 Showcase & Screenshots
* **v0.3.0 Update Showcase**: [Watch on YouTube](https://www.youtube.com/watch?v=AvF9Jzk62FE)

*(Drag and drop your screenshots here when editing on GitHub)*
![Preview](link-to-your-screenshot.png)

## 📥 Installation
1. Ensure you have **Fabric Loader** (`0.16.9+`) and **Meteor Client** for Minecraft **1.21.4** installed.
2. Download `Chum-dev-0.3.0.jar` from the [Releases](../../releases) tab.
3. Drop the `.jar` file into your `.minecraft/mods` folder and launch the game.

## 🛠️ Building from Source
1. Clone this repository.
2. Run `./gradlew build` (`gradlew build` on Windows) in the root directory.
3. Grab the compiled `.jar` from `build/libs/`.

## 📝 Changelog

### v0.3.0
* **Added**: **HealthBar**, **FloorMaster**, **NoUnsecureToast**, and **Module Profiles** (Save, Load, Delete).
* **Improved**:
    * **UI & Visuals**: Complete GUI Makeover across all Chum-dev menus.
    * **WallMiner**: Improved mining speed for faster block breaking.
* **Fixed**:
    * **WallTrail**: Fixed an alignment bug when side-placing directional blocks (logs, pillars, basalt, etc.).

### v0.2.2
* **Improved**:
    * **WallTrail Overhaul**: Added directional & state placements (stairs, pillars, logs, basalt, trapdoors), open/closed trapdoor and upper/lower slab controls, a 3x block placement verification system, and anti-cheat bypasses for Folia and GrimAC servers.
* **Fixed**:
    * **WallTrail**: Resolved duplicated settings sections in the module GUI and other minor placement/logic bugs.
    * **WallMiner**: Resolved duplicated settings sections in the module GUI.
* **Maintenance**: Updated `.github/workflows/dev_build.yml` to improve the automated build workflow.

### v0.2.1
* **Added**: **BlockDisguise** (with custom block rendering & state mixins), **SlowWalkSneak**, and **XCarry**.
* **Improved**:
    * **BetterTracers**: Added **Distance** and **Thickness** sliders (using `TracerGroup`).
    * **WallMiner**: Added a **Distance Ahead** slider and expanded the grid to **7x7**.
    * **WallTrail**: Expanded the grid to **7x7**.
* **Fixed**: Bug fixes and stability improvements for **WallMiner** and **WallTrail**.

### v0.1.1
* Initial release.
