# Mystic Tutorial - 2D Pixel Adventure Game

![Java 17](https://img.shields.io/badge/Java-17-orange?logo=openjdk&logoColor=white)
![LibGDX](https://img.shields.io/badge/LibGDX-1.13.5-red?logo=libgdx&logoColor=white)
![Ashley ECS](https://img.shields.io/badge/Ashley%20ECS-1.7.4-green)
![Box2D](https://img.shields.io/badge/Box2D-Physics-yellow)
![Gradle](https://img.shields.io/badge/Gradle-Build-blue?logo=gradle&logoColor=white)

A classic 2D top-down action adventure game featuring retro Pixel Art graphics. This project is built from scratch using **Java** and the **LibGDX** game framework to demonstrate clean coding practices, Object-Oriented Programming (OOP) concepts, software design patterns, and modern game engine architectures.

---

## 🚀 Key Technical Features

### 👾 1. Entity-Component-System (ECS) Architecture
Built using the **Ashley ECS** library, the project replaces the traditional, rigid inheritance chain with a highly flexible **composition-based** architecture.
*   **Entities**: Lightweight containers defined by a unique ID (e.g., Player, monsters, arrows, traps).
*   **Components**: Plain Old Java Objects (POJOs) containing only raw data (e.g., `Transform`, `Physic`, `Life`, `Inventory`).
*   **Systems**: Logic processors (e.g., `PhysicSystem`, `RenderSystem`, `AttackSystem`) that run sequentially every frame, processing only the entities that match specific component requirements.

### 📐 2. Deterministic Physics & Jitter-Free Rendering
Integrates the **Box2D** physics engine to handle collisions, friction, and movement.
*   **Fixed Timestep Simulation**: Runs the physics simulation loop at a constant interval ($1/60$s) regardless of rendering frame rates, ensuring identical game behavior across high-refresh-rate monitors and low-end devices.
*   **LERP (Linear Interpolation)**: Resolves rendering jitter by interpolating between the previous and current physics frame coordinates using a time accumulator, outputting smooth movements.
*   **Tunneling Protection**: Implements maximum frame time caps (Spike Lag Protection) to prevent high-speed entities (like the player or projectiles) from passing through walls during sudden frame rate drops.

### 🎨 3. MVVM UI Architecture & Reactive Bindings
Separates game logic from presentation using the **Model-View-ViewModel (MVVM)** pattern built on LibGDX's **Scene2D** library.
*   **View**: Contains raw UI rendering layouts (`Table`, `Image`, `ProgressBar`, `Label`).
*   **ViewModel**: Acts as a state manager and data publisher.
*   **Data Binding**: View components register as observers of the ViewModel using Java's native `PropertyChangeSupport`. When values like HP, Level, or Inventory counts change, the UI automatically updates.

### 🗺️ 4. Dynamic Tiled Map Integration
Integrates with **Tiled Map Editor** (`.tmx` format).
*   Automatically parses layer properties to generate static Box2D colliders (walls, trees, obstacles).
*   Scans map spawners to instantiate dynamic game entities (chests, triggers, portals, traps, and monsters) on demand.

### 🤖 5. Finite State Machine (FSM)
Employs `gdx-ai` state machines to control animations and entity behaviors. Transitions between states (`IDLE`, `WALK`, `ATTACK`, `DAMAGED`, `DEAD`, `ROLL`) are managed cleanly without nested `if-else` blocks.

### 💾 6. State Persistence (Save/Load)
Implements local serialization using structured JSON. Player stats (HP, Level, XP, Inventory, unlocked weapons, quest progress) are saved automatically when leaving a map and restored upon continuation.

---

## 🛠️ System Architecture

```mermaid
graph TD
    Launcher[Desktop Launcher] --> GdxGame[GdxGame Engine]
    GdxGame --> Screens[Screens: Loading, Menu, Game, GameOver]

    subgraph Game Screen & ECS Loop
        GameScreen[GameScreen] --> AshleyEngine[Ashley ECS Engine]
        AshleyEngine --> Systems[Systems: Controller, PhysicMove, Physic, AI, Attack, Render]
        AshleyEngine --> Entities[Entities]
        Entities --> Components[Components: Transform, Physic, Life, Inventory, Fsm]
    end

    subgraph Physics & Interaction
        PhysicSystem[PhysicSystem] --> Box2DWorld[Box2D World]
        Box2DWorld --> ContactListener[ContactListener]
        ContactListener --> TriggerSystem[TriggerSystem]
        ContactListener --> CombatSystem[AttackSystem / DamagedSystem]
    end

    subgraph Reactive HUD & Menu
        GameViewModel[GameViewModel] -- PropertyChangeSupport --> GameView[GameView UI]
        LifeSystem[LifeSystem] --> GameViewModel
    end
```

---

## The village fever

Talk to the Chief in the desert village. Follow the Hunter, the Monk and the Elder to investigate the fever before taking the southern trail. Read the stone tables in the three forest clearings to assemble the dungeon key. In Ice Land, look for the trainer, fisherman and blacksmith. Bring the key and the Glacial Blade to the dungeon, recover the cure and return to the Monk.

Use E to collect a weapon and V to equip it. Space swings a blade, fires an arrow along your facing direction or casts a fireball toward a nearby enemy. [Weapon motion preview](docs/ai-workflow/namphong/w1/motion.gif)

## 🎮 Controls

Press Tab to see the current area and your region in the journey. The red diamond marks your position. Hover over a turquoise NPC or a gold exit to see the name or destination. Some exits require quest progress.

| Action | Key |
|---|---|
| **Move Up / Down / Left / Right** | `W` / `S` / `A` / `D` (or Arrow Keys) |
| **Attack / Select Option** | `SPACE` |
| **Roll / Dash** | `LEFT SHIFT` |
| **Interact with a chest, weapon or NPC** | `E` |
| **Enter a portal** | Walk into the marked area |
| **Use Health Potion** | `H` |
| **Switch Weapon** | `V` |
| **Open or close the area map** | `Tab` |
| **Open inventory** | `I` |
| **Open Quest Log** | `Q` |
| **Pause / Return to Menu** | `ESCAPE` |

---

## 📁 Repository Layout

| Path | Category | Purpose |
|---|---|---|
| `core/` | Code | Game engine, Ashley ECS systems/components, MVVM UI, save/load, and maps |
| `lwjgl3/` | Code | Desktop launcher, packaging, and `regressionTest` verification checks |
| `util/` | Tool (Gradle) | Texture packer (`:util:packTextures`, reads `assets_raw/objects` -> `assets/graphics`) |
| `assets/` | Runtime | Packaged audio, graphics, maps and UI. Git and JAR builds exclude local `save.json*` files. |
| `assets_raw/` | Source | Unpackaged working art/UI sources (`objects/`, `ui/`, `Outdoor decoration/`) |
| `assets_raw/vendor/` | Source | Intact third-party source asset packs (`2D Pixel Dungeon Asset Pack v2.0/`, `Ninja Adventure - Asset Pack/`) |
| `assets_raw/ui/sceneComposer.scmp` | Source | Historical Skin Composer project. Relink absolute Windows paths before editing. |
| `assets_raw/previews/chests/` | Source | Original chest previews from NamPhong, excluded from the game package. |
| `tools/art/` | Python | Art helpers. The original `giant_blue_samurai` input for `copy_samurai.py` is missing. |
| `tools/legacy/` | Python | One-off map and art scripts with crop samples. Pass a source PNG to `copy_jungle_map_key.py`. |

The unused Tiled editor tileset `assets/maps/object_ice.tsx` references the Ninja Adventure pack in `assets_raw/vendor/`.

---

## ⚙️ Setup and Installation

### Prerequisites
*   Java Development Kit **(JDK) 17** or higher installed (Gradle compiles with `--release 17` / Java 17 bytecode output across all subprojects).
*   An IDE (e.g., IntelliJ IDEA or Eclipse) with Gradle support.

### Build and verify from the repository root
```bash
# Build, run regression tests, and verify JAR packaging (no local saves leaked)
./gradlew --no-daemon build test :lwjgl3:dist

# Individual verification tasks (also run by check/test)
./gradlew --no-daemon :lwjgl3:verifyMovementAndDash :lwjgl3:verifySaveAndQuest :lwjgl3:verifyCombatAndDeath :lwjgl3:verifyPackaging

```

Run Python helpers from the repository root. Read their headers first because some edit assets and maps in place. Use `./gradlew :util:packTextures` only when regenerating the atlas from `assets_raw/objects`.

### Run in Development Mode
Clone the repository, open a terminal in the root directory, and execute:
```bash
# On Windows (PowerShell / Git Bash)
./gradlew lwjgl3:run

# On Windows (Command Prompt - CMD)
gradlew lwjgl3:run

# On Linux / macOS
chmod +x gradlew
./gradlew lwjgl3:run
```

### Build a Standalone Distribution (.jar)
Compile the project and bundle all resources into a single executable JAR file:
```bash
./gradlew lwjgl3:dist
```
Once the build is complete, the executable file will be generated under:
`lwjgl3/build/libs/mystictutorial-1.0.0.jar`

You can run this file directly on any machine with Java 17+ installed (local saves are written to the working directory, so run from a separate folder if you want an isolated save):
```bash
java -jar lwjgl3/build/libs/mystictutorial-1.0.0.jar
```

---

## 🎨 Asset Credits
*   **Graphics**: [Cute Fantasy RPG Assets by Kenney/Kenmi-art](https://kenmi-art.itch.io/cute-fantasy-rpg)
*   **Character Art**: [2D Pixel Art Training Dummy by Elthen](https://elthen.itch.io/2d-pixel-art-training-dummy)
*   **Music**: [JRPG Collection by Yubatake](https://yubatake.bandcamp.com/album/jrpg-collection) & [8-Bit Fantasy Adventure Music by XDeviruchi](https://xdeviruchi.itch.io/8-bit-fantasy-adventure-music-pack)
*   **UI Assets**: [Complete UI Essential Pack by Crusenho](https://crusenho.itch.io/complete-ui-essential-pack) & [UI Pack Forest by Toffeecraft](https://toffeecraft.itch.io/ui-user-interface-forest)
*   **Sound Effects**: Generated using [sfxr.me](https://sfxr.me/)
