package dev.greatsea;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.BreezeWindCharge;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Server-side controls for the orbital silos and the pearl launcher's redstone pulse. */
public final class OrbitalRuntime {
    private static final int LOAD_TICKS = 600, STAB_DELAY = 6, ORBITAL_TIME_SCALE = 64;
    private static final int BREEZE_SHOT_TICKS = 15 + 4 + 10;
    private static final long LOADING_WINDOW_MILLIS = 600_000;
    private static final BigInteger ALL_STOCKED =
            BigInteger.ONE.shiftLeft(FarlandsOrbitals.SILOS).subtract(BigInteger.ONE);
    private static final int[] NUKE_RING_COUNTS = {22, 40, 55, 66, 79, 89, 94, 103, 112};
    private static final int NUKE_FUSE = 78, NUKE_SPREAD_DELAY = 6;
    private static final TicketType NUKE_TICKET = new TicketType(
            400L, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED);
    private static final TicketType STAB_TICKET = new TicketType(40L, TicketType.FLAG_LOADING);
    private static final String ROD_CHARGE = "unstableterrain.orbital_charge";
    public static final String BREEZE_TAG = "unstableterrain.orbital_breeze";
    public static final String GOLEM_TAG = "unstableterrain.orbital_golem";
    private static final Map<MinecraftServer, OrbitalRuntime> INSTANCES = new WeakHashMap<>();

    enum Shot {
        STAB("Stab Shot"),
        NUKE("Nuke Shot");

        final String title;

        Shot(String title) {
            this.title = title;
        }

        static Shot at(int silo) {
            return (silo & 1) == 0 ? STAB : NUKE;
        }
    }

    private record Magazine(
            boolean leverOn, long expiresAt, BigInteger stocked, BigInteger damaged, Map<UUID, Shot> charges) {
        boolean ready() {
            return leverOn && expiresAt > System.currentTimeMillis();
        }

        boolean available(int silo) {
            return ready() && stocked.testBit(silo) && !damaged.testBit(silo);
        }
    }

    private static final class Cast {
        final ItemStack rod;
        final ServerLevel source;
        FishingHook bobber;
        int silo = -1;
        Pull pull;
        boolean departed;

        Cast(ItemStack rod, ServerLevel source) {
            this.rod = rod;
            this.source = source;
        }
    }

    private record Pull(Vec3 before, int expires) {}

    private record Launch(ServerLevel world, BlockPos origin, int expires) {}

    private record Nuke(ServerLevel world, BlockPos center, ServerPlayer owner, ItemStack rod, UUID token, int expires) {}

    private record NukeBurst(Nuke shot, PrimedTnt core, int spreadAt) {}

    public static final class Stab extends ExplosionDamageCalculator {
        public static final int WIDTH = 15, DEPTH = 14, LAYERS = 123, MOUTH = 4;
        private static final short[][] PROFILE = readProfile();
        final ServerLevel world;
        final BlockPos target;
        final ServerPlayer owner;
        final int startsAt;
        final int surface, rotation;
        int y;

        Stab(ServerLevel world, BlockPos target, ServerPlayer owner, int startsAt) {
            this.world = world;
            this.target = target;
            this.owner = owner;
            this.startsAt = startsAt;
            surface = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target.getX(), target.getZ()) - 1;
            rotation = world.getRandom().nextInt(4);
            y = world.getMaxY();
        }

        static short[][] profileCopy() {
            short[][] copy = new short[PROFILE.length][];
            for (int i = 0; i < PROFILE.length; i++) {
                copy[i] = PROFILE[i].clone();
            }
            return copy;
        }

        private static short[][] readProfile() {
            InputStream stream = OrbitalRuntime.class.getResourceAsStream("/assets/unstableterrain/farlands/stab-shot-profile.bin");
            if (stream != null) {
                try (var in = new DataInputStream(stream)) {
                    var layers = new short[LAYERS][DEPTH];
                    for (short[] layer : layers) {
                        for (int z = 0; z < layer.length; z++) {
                            layer[z] = in.readShort();
                        }
                    }
                    return layers;
                } catch (IOException e) {
                    throw new ExceptionInInitializerError(e);
                }
            }
            return proceduralProfile();
        }

        /** Clean-room procedural biting orbital shaft mask (123 layers x 14 rows x 15 cols). */
        private static short[][] proceduralProfile() {
            short[][] layers = new short[LAYERS][DEPTH];
            for (int layerIndex = 0; layerIndex < LAYERS; layerIndex++) {
                double phase = layerIndex * 0.23;
                double baseRadius = layerIndex >= LAYERS - MOUTH
                        ? 4.9 + 0.5 * ((layerIndex - (LAYERS - MOUTH)) / (double) MOUTH)
                        : 3.1 + 1.05 * Math.sin(phase) + 0.45 * Math.cos(phase * 1.7);
                for (int pz = 0; pz < DEPTH; pz++) {
                    int row = 0;
                    for (int px = 0; px < WIDTH; px++) {
                        double dx = px - 7.0;
                        double dz = pz - 6.5;
                        double angle = Math.atan2(dz, dx);
                        double tooth = 0.75 * Math.sin(angle * 4.0 + phase * 1.3)
                                + 0.35 * Math.cos(angle * 7.0 - phase * 0.9);
                        double r2 = dx * dx + dz * dz;
                        double limit = Math.max(1.8, baseRadius + tooth);
                        if (r2 <= limit * limit) {
                            row |= (1 << px);
                        }
                    }
                    // Ensure at least a core channel remains open so blasts never stall.
                    if (pz >= 5 && pz <= 8) {
                        row |= (0b11111 << 5);
                    }
                    layers[layerIndex][pz] = (short) row;
                }
            }
            return layers;
        }

        private short[] layer(int atY) {
            int depth = Math.max(0, surface - atY);
            if (depth < LAYERS) return PROFILE[LAYERS - 1 - depth];
            int end = LAYERS - MOUTH - 1;
            int folded = (depth - LAYERS + 1) % (2 * end);
            return PROFILE[Math.min(folded, 2 * end - folded)];
        }

        @Override
        public boolean shouldBlockExplode(
                Explosion explosion, BlockGetter view, BlockPos pos, BlockState state, float power) {
            int x = pos.getX() - target.getX(), z = pos.getZ() - target.getZ();
            int profileX = 7 + switch (rotation) {
                case 1 -> z;
                case 2 -> -x;
                case 3 -> -z;
                default -> x;
            };
            int profileZ = 7 + switch (rotation) {
                case 1 -> -x;
                case 2 -> -z;
                case 3 -> x;
                default -> z;
            };
            return profileX >= 0
                    && profileX < WIDTH
                    && profileZ >= 0
                    && profileZ < DEPTH
                    && (layer(pos.getY())[profileZ] & (1 << profileX)) != 0
                    && world.getWorldBorder().isWithinBounds(pos);
        }

        private boolean hasBlocks(int y, BlockPos.MutableBlockPos pos) {
            short[] layer = layer(y);
            for (int z = 0; z < DEPTH; z++) {
                int row = layer[z] & 0xFFFF;
                while (row != 0) {
                    int dx = Integer.numberOfTrailingZeros(row) - 7, dz = z - 7;
                    int x = switch (rotation) {
                        case 1 -> -dz;
                        case 2 -> -dx;
                        case 3 -> dz;
                        default -> dx;
                    };
                    int zz = switch (rotation) {
                        case 1 -> dx;
                        case 2 -> -dz;
                        case 3 -> -dx;
                        default -> dz;
                    };
                    if (!world.getBlockState(pos.set(target.getX() + x, y, target.getZ() + zz)).isAir()) return true;
                    row &= row - 1;
                }
            }
            return false;
        }

        boolean tick(int now) {
            if (now < startsAt) return false;
            int floor = world.getMinY();
            var pos = new BlockPos.MutableBlockPos();
            for (int batch = 0; batch < 12 && y >= floor; y--) {
                if (!hasBlocks(y, pos)) continue;
                double span = surface - y < MOUTH ? 1.85 : 1.35;
                int quadrant = (y + rotation) & 3;
                double x = target.getX() + .5 + ((quadrant & 2) == 0 ? -span : span) + (world.getRandom().nextDouble() - .5) * .5;
                double z = target.getZ() + .5 + ((quadrant & 1) == 0 ? -span : span) + (world.getRandom().nextDouble() - .5) * .5;
                // Overlapping charges open solid rock before the outer rays reach the shaft walls.
                for (int charge = 0; charge < 3 && hasBlocks(y, pos); charge++) {
                    world.explode(
                            owner,
                            Explosion.getDefaultDamageSource(world, owner),
                            this,
                            x,
                            y + .55,
                            z,
                            4.0f,
                            false,
                            Level.ExplosionInteraction.TNT);
                }
                batch++;
            }
            return y < floor;
        }
    }

    private final Path file;
    private final Map<ServerPlayer, Cast> casts = new WeakHashMap<>();
    private final Map<ServerPlayer, Launch> launchers = new WeakHashMap<>();
    private final List<Stab> stabs = new ArrayList<>();
    private Magazine magazine;
    private int loadTicks, clock, breezeTicks;
    private boolean fastSky;
    private Nuke pendingNuke;
    private NukeBurst nukeBurst;
    private int nukeCooldown;
    private ServerLevel flyingNukeWorld;

    private OrbitalRuntime(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve("unstableterrain-orbitals.properties");
        magazine = read();
    }

    private static OrbitalRuntime runtime(ServerLevel world) {
        return INSTANCES.computeIfAbsent(world.getServer(), OrbitalRuntime::new);
    }

    private static boolean active(ServerLevel world) {
        return StructurePolicy.enabled() && FarlandsWorld.supported(world.getServer().overworld());
    }

    private static boolean loaded(ServerLevel world, BlockPos pos) {
        return world.hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static void feedback(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text), true);
    }

    private static Holder<WorldClock> overworldClock(ServerLevel world) {
        return world.dimensionType()
                .defaultClock()
                .orElseGet(() -> world.registryAccess()
                        .lookupOrThrow(Registries.WORLD_CLOCK)
                        .getOrThrow(WorldClocks.OVERWORLD));
    }

    private Magazine read() {
        if (!Files.exists(file)) return new Magazine(false, 0, ALL_STOCKED, BigInteger.ZERO, Map.of());
        var properties = new java.util.Properties();
        try (var in = Files.newBufferedReader(file)) {
            properties.load(in);
            var charges = new HashMap<UUID, Shot>();
            for (String key : properties.stringPropertyNames()) {
                if (key.startsWith("rod.")) {
                    charges.put(UUID.fromString(key.substring(4)), Shot.valueOf(properties.getProperty(key)));
                }
            }
            boolean leverOn = Boolean.parseBoolean(properties.getProperty("leverOn", "false"));
            long expiresAt = leverOn ? Long.parseLong(properties.getProperty("expiresAt", "0")) : 0;
            var stocked = new BigInteger(properties.getProperty("stocked", "0")).and(ALL_STOCKED);
            var damaged = new BigInteger(properties.getProperty("damaged", "0")).and(ALL_STOCKED);
            return new Magazine(leverOn, expiresAt, stocked, damaged, Map.copyOf(charges));
        } catch (IOException | IllegalArgumentException error) {
            GreatSea.LOGGER.error("Could not read Orbital magazine {}", file, error);
            return new Magazine(false, 0, BigInteger.ZERO, BigInteger.ZERO, Map.of());
        }
    }

    private boolean save(Magazine next) {
        var properties = new java.util.Properties();
        properties.setProperty("ready", Boolean.toString(next.ready()));
        properties.setProperty("leverOn", Boolean.toString(next.leverOn));
        properties.setProperty("expiresAt", Long.toString(next.expiresAt));
        properties.setProperty("stocked", next.stocked.toString());
        properties.setProperty("damaged", next.damaged.toString());
        next.charges.forEach((token, shot) -> properties.setProperty("rod." + token, shot.name()));
        try {
            Path temporary = Files.createTempFile(file.getParent(), "unstableterrain-orbitals-", ".tmp");
            try {
                try (var output = Files.newBufferedWriter(temporary)) {
                    properties.store(output, "Unstable Terrain Orbital magazine");
                }
                try {
                    Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException error) {
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                }
                magazine = next;
                return true;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException error) {
            GreatSea.LOGGER.error("Could not save Orbital magazine {}", file, error);
            return false;
        }
    }

    public static void stopped(MinecraftServer server) {
        INSTANCES.remove(server);
    }

    public static ServerLevel flyingNukeWorld(MinecraftServer server) {
        var runtime = INSTANCES.get(server);
        return runtime != null && runtime.clock < runtime.nukeCooldown ? runtime.flyingNukeWorld : null;
    }

    public static boolean controlMob(Set<String> tags) {
        return tags.contains(BREEZE_TAG) || tags.contains(GOLEM_TAG);
    }

    public static void blockBroken(ServerLevel world, BlockPos pos) {
        if (pos.getX() < GreatSea.FARLANDS.entryBoundary || world.dimension() != Level.OVERWORLD || !active(world))
            return;
        int silo = FarlandsOrbitals.section(FarlandsOrbitals.b(pos.getX(), pos.getZ()));
        if (silo < 0
                || silo >= FarlandsOrbitals.SILOS
                || !FarlandsOrbitals.hasBlock(world.getSeed(), pos.getX(), pos.getY(), pos.getZ())) return;
        var runtime = runtime(world);
        var magazine = runtime.magazine;
        if (magazine.damaged.testBit(silo)) return;
        runtime.save(new Magazine(
                magazine.leverOn,
                magazine.expiresAt,
                magazine.stocked,
                magazine.damaged.setBit(silo),
                magazine.charges));
    }

    public static void tick(MinecraftServer server) {
        var world = server.overworld();
        if (!active(world)) return;
        var system = runtime(world);
        system.clock++;
        system.control(world);
        for (var player : server.getPlayerList().getPlayers()) {
            system.renameLegacyRod(player.getMainHandItem());
            system.renameLegacyRod(player.getOffhandItem());
            system.updateCast(player);
            system.updateLauncher(player);
        }
        system.stabs.removeIf(stab -> stab.tick(system.clock));
        system.updateNuke();
    }

    private void control(ServerLevel world) {
        BlockPos lever = FarlandsOrbitals.controlLever(world.getSeed());
        if (!loaded(world, lever)) {
            restoreClock(world);
            return;
        }
        BlockState state = world.getBlockState(lever);
        // The signed switch is powered in the original schematic with its lamp off.
        boolean on = state.is(Blocks.LEVER) && !state.getValue(BlockStateProperties.POWERED);
        if (!on) {
            if (magazine.leverOn) {
                var disabled = new Magazine(false, 0, magazine.stocked, magazine.damaged, magazine.charges);
                if (!save(disabled)) magazine = disabled;
            }
            loadTicks = 0;
            breezeTicks = 0;
            restoreClock(world);
            return;
        }
        if (!world.isPositionEntityTicking(lever)) {
            restoreClock(world);
            return;
        }
        if (!magazine.leverOn) {
            if (!save(new Magazine(true, 0, magazine.stocked, magazine.damaged, magazine.charges))) return;
            notifyPlatform(world, lever, "Charging Orbitals. Leave the lever on for 30 seconds.");
        }
        if (!fastSky) {
            ServerClockManager clockManager = world.getServer().clockManager();
            clockManager.setRate(overworldClock(world), (float) ORBITAL_TIME_SCALE);
            world.getServer().getPlayerList().broadcastAll(clockManager.createFullSyncPacket());
            fastSky = true;
        }
        speedUpBreeze(world, new AABB(lever).inflate(18));
        if (magazine.expiresAt == 0 && Math.min(++loadTicks, LOAD_TICKS) == LOAD_TICKS) {
            loadTicks = LOAD_TICKS;
            if (save(new Magazine(
                    true,
                    System.currentTimeMillis() + LOADING_WINDOW_MILLIS,
                    ALL_STOCKED,
                    magazine.damaged,
                    magazine.charges)))
                notifyPlatform(world, lever, "Orbitals armed. Keep the lever on and load a rod within ten minutes.");
        }
    }

    private void restoreClock(ServerLevel world) {
        if (!fastSky) return;
        fastSky = false;
        ServerClockManager clockManager = world.getServer().clockManager();
        clockManager.setRate(overworldClock(world), 1.0f);
        world.getServer().getPlayerList().broadcastAll(clockManager.createFullSyncPacket());
    }

    private void speedUpBreeze(ServerLevel world, AABB platform) {
        var breezes = world.getEntitiesOfClass(
                Breeze.class, platform, b -> b.isAlive() && b.entityTags().contains(BREEZE_TAG));
        if (breezes.isEmpty()) return;
        var golems = world.getEntitiesOfClass(
                IronGolem.class, platform, g -> g.isAlive() && g.entityTags().contains(GOLEM_TAG));
        if (golems.isEmpty()) return;
        var golem = golems.getFirst();
        breezeTicks += ORBITAL_TIME_SCALE;
        int shots = breezeTicks / BREEZE_SHOT_TICKS;
        breezeTicks %= BREEZE_SHOT_TICKS;
        for (var breeze : breezes) {
            breeze.getBrain().setMemoryWithExpiry(MemoryModuleType.BREEZE_SHOOT_CHARGING, Unit.INSTANCE, 2L);
            for (int shot = 0; shot < shots; shot++) {
                Projectile.spawnProjectileUsingShoot(
                        new BreezeWindCharge(breeze, world),
                        world,
                        ItemStack.EMPTY,
                        golem.getX() - breeze.getX(),
                        golem.getY(.3) - breeze.getFiringYPosition(),
                        golem.getZ() - breeze.getZ(),
                        .7f,
                        5 - world.getDifficulty().getId() * 4);
            }
        }
    }

    private static void notifyPlatform(ServerLevel world, BlockPos lever, String text) {
        Vec3 center = Vec3.atCenterOf(lever);
        for (var player : world.players()) {
            if (player.position().distanceToSqr(center) < 32 * 32) feedback(player, text);
        }
    }

    /** Returns true when a charged rod use was handled instead of normal fishing. */
    public static boolean rod(ServerPlayer player, InteractionHand hand, boolean freshCast) {
        var world = player.level();
        if (!active(world)) return false;
        var system = runtime(world);
        var stack = player.getItemInHand(hand);
        UUID token = charge(stack);
        if (token != null) {
            system.fire(player, stack, token);
            return true;
        }
        if (freshCast && world.dimension() == Level.OVERWORLD) system.casts.put(player, new Cast(stack, world));
        else if (!freshCast) cancelCast(player);
        return false;
    }

    public static void cancelCast(ServerPlayer player) {
        var system = INSTANCES.get(player.level().getServer());
        if (system != null) system.casts.remove(player);
    }

    private static UUID charge(ItemStack stack) {
        String tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag()
                .getStringOr(ROD_CHARGE, "");
        if (tag.isEmpty()) return null;
        try {
            return UUID.fromString(tag);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private void renameLegacyRod(ItemStack stack) {
        var name = stack.get(DataComponents.CUSTOM_NAME);
        if (!stack.is(Items.FISHING_ROD) || name == null || !name.getString().endsWith(" (single use)")) return;
        Shot shot = magazine.charges.get(charge(stack));
        if (shot != null) stack.set(DataComponents.CUSTOM_NAME, Component.literal(shot.title));
    }

    private static boolean carries(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i) == stack) return true;
        }
        return player.getOffhandItem() == stack;
    }

    private void updateCast(ServerPlayer player) {
        Cast cast = casts.get(player);
        if (cast == null) return;
        if (!carries(player, cast.rod)) {
            casts.remove(player);
            return;
        }
        if (cast.pull != null) {
            if (!magazine.available(cast.silo)) {
                explainUnavailable(player, cast.silo);
                casts.remove(player);
                return;
            }
            Pull pull = cast.pull;
            var world = player.level();
            var plate = FarlandsOrbitals.plate(cast.source.getSeed(), cast.silo);
            boolean travelled = world == cast.source
                    && player.position().distanceToSqr(pull.before) >= 2500
                    && player.position().distanceToSqr(Vec3.atCenterOf(plate)) >= 2500;
            if (!cast.departed && travelled) {
                cast.departed = true;
                cast.pull = new Pull(pull.before, clock + 600);
                if (cast.source.isPositionEntityTicking(plate)) feedback(player, "Waiting for the silo to unload.");
            } else if (clock >= pull.expires) {
                if (cast.departed) {
                    feedback(player, "The silo stayed loaded. Relink the rod to try again.");
                    casts.remove(player);
                } else {
                    cast.pull = null;
                }
                return;
            }
            if (cast.departed && world == cast.source && !cast.source.isPositionEntityTicking(plate)) {
                issue(player, cast);
                casts.remove(player);
            }
            return;
        }
        var world = player.level();
        var hook = player.fishing;
        if (world != cast.source) {
            casts.remove(player);
            return;
        }
        if (hook == null) {
            // The linked bobber can disappear as its chunk leaves simulation.
            if (cast.silo < 0) casts.remove(player);
            return;
        }
        cast.bobber = hook;
        var pos = hook.blockPosition();
        if (Math.abs(pos.getX() - FarlandsOrbitals.plate(world.getSeed(), 0).getX()) > 2) {
            cast.silo = -1;
            return;
        }
        int silo = FarlandsOrbitals.nearestSilo(pos);
        var plate = FarlandsOrbitals.plate(world.getSeed(), silo);
        if (hook.position().distanceToSqr(Vec3.atBottomCenterOf(plate)) > 1.1 * 1.1
                || !loaded(world, plate)
                || !world.getBlockState(plate).is(Blocks.OAK_PRESSURE_PLATE)) {
            cast.silo = -1;
        } else if (cast.silo != silo) {
            cast.silo = silo;
            if (magazine.available(silo))
                feedback(player, Shot.at(silo).title + " linked. Have a partner pull your pearl stasis at least 50 blocks away.");
            else explainUnavailable(player, silo);
        }
    }

    /** Records the player position immediately before an ender-pearl pull. */
    public static void beforePull(ServerPlayer player) {
        Cast cast = validPull(player);
        if (cast != null) runtime(cast.source).beginPull(player, cast);
    }

    private void beginPull(ServerPlayer player, Cast cast) {
        cast.departed = false;
        cast.pull = new Pull(player.position(), clock + 10);
    }

    public static boolean blocksPortal(ServerLevel world, int x, int z) {
        return FarlandsWorld.supported(world)
                && FarlandsWorld.contains(x, z)
                && (!GameplaySettings.Rule.FARLANDS_PORTALS.enabled()
                        || !SpokelandsTerrain.contains(x, z)
                                && FarlandsTerrain.stage(x, z) == FarlandsTerrain.Stage.ORBITALS);
    }

    public static int simulatePull(ServerPlayer player) throws CommandSyntaxException {
        Cast cast = validPull(player);
        if (cast == null) throw pullError("Link a fishing rod to an armed Orbital station first.");
        var world = cast.source;
        var plate = FarlandsOrbitals.plate(world.getSeed(), cast.silo);
        // Clear the entity-ticking radius even when a solo player has increased simulation distance.
        int distance = Math.max(56, (world.getServer().getPlayerList().getSimulationDistance() + 2) * 16);
        int x = Math.max(player.getBlockX(), plate.getX()) + distance;
        int originZ = player.getBlockZ();
        var system = runtime(world);
        for (int offset = 0; offset <= 16; offset += 4) {
            int z = originZ + offset;
            if (!world.getWorldBorder().isWithinBounds(new BlockPos(x, player.getBlockY(), z))) continue;
            int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            var feet = new BlockPos(x, y, z);
            if (y <= world.getMinY()
                    || y >= world.getMaxY()
                    || !world.getBlockState(feet.below()).isRedstoneConductor(world, feet.below())
                    || !world.getBlockState(feet).isAir()
                    || !world.getBlockState(feet.above()).isAir()) continue;
            system.beginPull(player, cast);
            if (player.teleportTo(world, x + .5, y, z + .5, Set.of(), player.getYRot(), player.getXRot(), true))
                return 1;
            cast.pull = null;
            break;
        }
        throw pullError("Could not find a safe landing for the test pull.");
    }

    private static CommandSyntaxException pullError(String message) {
        return new SimpleCommandExceptionType(Component.literal(message)).create();
    }

    private static Cast validPull(ServerPlayer player) {
        var world = player.level();
        if (world.dimension() != Level.OVERWORLD || !active(world)) return null;
        var system = runtime(world);
        Cast cast = system.casts.get(player);
        if (cast == null || cast.source != world || cast.departed || cast.silo < 0 || !carries(player, cast.rod))
            return null;
        var plate = FarlandsOrbitals.plate(world.getSeed(), cast.silo);
        if (world.isPositionEntityTicking(plate)
                && (cast.bobber == null
                        || cast.bobber != player.fishing
                        || cast.bobber.position().distanceToSqr(Vec3.atBottomCenterOf(plate)) > 1.1 * 1.1
                        || !world.getBlockState(plate).is(Blocks.OAK_PRESSURE_PLATE))) return null;
        return system.magazine.available(cast.silo) ? cast : null;
    }

    private void issue(ServerPlayer player, Cast cast) {
        if (!magazine.available(cast.silo)) {
            explainUnavailable(player, cast.silo);
            return;
        }
        var token = UUID.randomUUID();
        Shot shot = Shot.at(cast.silo);
        var charges = new HashMap<>(magazine.charges);
        charges.put(token, shot);
        if (!save(new Magazine(
                magazine.leverOn,
                magazine.expiresAt,
                magazine.stocked.clearBit(cast.silo),
                magazine.damaged,
                Map.copyOf(charges)))) return;
        CustomData.update(DataComponents.CUSTOM_DATA, cast.rod, data -> data.putString(ROD_CHARGE, token.toString()));
        cast.rod.set(DataComponents.CUSTOM_NAME, Component.literal(shot.title));
        feedback(player, shot.title + " loaded. Look at a target block and cast to fire.");
    }

    private void explainUnavailable(ServerPlayer player, int silo) {
        feedback(
                player,
                magazine.damaged.testBit(silo)
                        ? "This Orbital station is damaged."
                        : "Turn on the lever for 30 seconds and keep it on to load this station.");
    }

    private void fire(ServerPlayer player, ItemStack rod, UUID token) {
        var world = player.level();
        Shot shot = magazine.charges.get(token);
        if (shot == null) {
            feedback(player, "This Orbital rod has already been spent.");
            return;
        }
        var from = player.getEyePosition();
        HitResult hit = world.clip(new ClipContext(
                from,
                from.add(player.getViewVector(1).scale(128)),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                player));
        boolean hitBlock = hit.getType() == HitResult.Type.BLOCK;
        BlockPos block = hitBlock ? ((BlockHitResult) hit).getBlockPos() : BlockPos.containing(hit.getLocation());
        if ((shot == Shot.NUKE && !hitBlock) || !world.getWorldBorder().isWithinBounds(block) || !loaded(world, block)) {
            feedback(player, "Aim at a loaded block within 128 blocks.");
            return;
        }
        if (shot == Shot.STAB && stabs.size() >= 4) {
            feedback(player, "Wait for the current Stab Shots to finish.");
            return;
        }
        if (shot == Shot.NUKE) {
            if (pendingNuke != null || clock < nukeCooldown) {
                feedback(player, "Wait for the current Nuke Shot to finish.");
                return;
            }
            if (!world.getWorldBorder().isWithinBounds(block.offset(52, 0, 52))
                    || !world.getWorldBorder().isWithinBounds(block.offset(-52, 0, -52))) {
                feedback(player, "Choose a target farther from the world border.");
                return;
            }
            world.getChunkSource().addTicketWithRadius(NUKE_TICKET, ChunkPos.containing(block), 6);
            pendingNuke = new Nuke(world, block, player, rod, token, clock + 200);
            return;
        }
        if (!spend(player, rod, token)) return;
        world.getChunkSource().addTicketWithRadius(STAB_TICKET, ChunkPos.containing(block), 1);
        stabs.add(new Stab(world, block, player, clock + STAB_DELAY));
    }

    private boolean spend(ServerPlayer player, ItemStack rod, UUID token) {
        if (!magazine.charges.containsKey(token)) return false;
        var charges = new HashMap<>(magazine.charges);
        charges.remove(token);
        if (!save(new Magazine(
                magazine.leverOn, magazine.expiresAt, magazine.stocked, magazine.damaged, Map.copyOf(charges))))
            return false;
        rod.shrink(1);
        player.level()
                .playSound(null, player.blockPosition(), SoundEvents.ITEM_BREAK.value(), SoundSource.PLAYERS, .8f, 1f);
        return true;
    }

    private void updateNuke() {
        if (nukeBurst != null && clock >= nukeBurst.spreadAt) {
            spreadNuke(nukeBurst);
            nukeBurst = null;
        }
        Nuke nuke = pendingNuke;
        if (nuke == null) return;
        if (!carries(nuke.owner, nuke.rod) || nuke.owner.level() != nuke.world || clock >= nuke.expires) {
            pendingNuke = null;
            feedback(nuke.owner, "Nuke canceled before launch.");
            return;
        }
        BlockPos center = nuke.center;
        for (int x = (center.getX() - 52) >> 4; x <= (center.getX() + 52) >> 4; x++) {
            for (int z = (center.getZ() - 52) >> 4; z <= (center.getZ() + 52) >> 4; z++) {
                if (!nuke.world.isPositionEntityTicking(new BlockPos(x * 16, center.getY(), z * 16))) return;
            }
        }
        pendingNuke = null;
        if (!spend(nuke.owner, nuke.rod, nuke.token)) return;
        nukeCooldown = clock + 125;
        flyingNukeWorld = nuke.world;
        double startY = Math.min(nuke.world.getMaxY() - 1, center.getY() + 72);
        var core = tnt(nuke.world, center.getX() + .5, startY, center.getZ() + .5, nuke.owner, NUKE_FUSE, Vec3.ZERO);
        nukeBurst = new NukeBurst(nuke, core, clock + NUKE_SPREAD_DELAY);
    }

    private static void spreadNuke(NukeBurst burst) {
        PrimedTnt core = burst.core;
        if (core.isRemoved() || core.getFuse() <= 0) return;
        int fuse = core.getFuse();
        double distancePerUnitVelocity = (1 - Math.pow(.98, fuse)) / .02;
        var random = burst.shot.world.getRandom();
        for (int ring = 0; ring < NUKE_RING_COUNTS.length; ring++) {
            double radius = ring == 0 ? 6.0 : 7.0 + ring * 5.5;
            double spread = ring / (double) (NUKE_RING_COUNTS.length - 1);
            int cells = NUKE_RING_COUNTS[ring];
            var gaps = new double[cells];
            double perimeter = 0;
            for (int cell = 0; cell < cells; cell++) {
                double gap = 1 + (random.nextDouble() - .5) * (.36 + .8 * spread);
                if (random.nextDouble() < .05 + .16 * spread) gap += .35 + random.nextDouble() * (.45 + 1.4 * spread);
                gaps[cell] = gap;
                perimeter += gap;
            }
            double angle = random.nextDouble() * Math.TAU;
            double phase = random.nextDouble() * Math.TAU;
            for (int cell = 0; cell < cells; cell++) {
                double radialJitter = (random.nextDouble() - .5) * (.22 + .62 * spread);
                double radialDrift = Math.sin(angle * 3 + phase) * (.12 + .16 * spread);
                double speed = (radius + radialJitter + radialDrift) / distancePerUnitVelocity;
                var velocity = new Vec3(Math.cos(angle) * speed, core.getDeltaMovement().y, Math.sin(angle) * speed);
                tnt(burst.shot.world, core.getX(), core.getY(), core.getZ(), burst.shot.owner, fuse, velocity);
                angle += Math.TAU * gaps[cell] / perimeter;
            }
        }
    }

    private static PrimedTnt tnt(
            ServerLevel world, double x, double y, double z, ServerPlayer owner, int fuse, Vec3 velocity) {
        var tnt = new PrimedTnt(world, x, y, z, owner);
        tnt.setDeltaMovement(velocity);
        tnt.setFuse(fuse);
        world.addFreshEntity(tnt);
        return tnt;
    }

    /** Observe the portable launcher button without replacing its vanilla interaction. */
    public static void useBlock(ServerPlayer player, InteractionHand hand, BlockPos pos) {
        var world = player.level();
        if (world.dimension() != Level.OVERWORLD || !active(world)) return;
        if (hand == InteractionHand.MAIN_HAND && world.getBlockState(pos).is(Blocks.POLISHED_BLACKSTONE_BUTTON)) {
            var system = runtime(world);
            var origin = pos.subtract(PearlLauncher.BUTTON);
            if (PearlLauncher.matches(world, origin))
                system.launchers.put(player, new Launch(world, origin, system.clock + 24));
        }
    }

    private void updateLauncher(ServerPlayer player) {
        Launch launch = launchers.get(player);
        if (launch == null) return;
        if (clock >= launch.expires || player.level() != launch.world) {
            launchers.remove(player);
            return;
        }
        var world = launch.world;
        var pulse = world.getBlockState(launch.origin.offset(PearlLauncher.REPEATER));
        if (!pulse.is(Blocks.REPEATER) || !pulse.getValue(BlockStateProperties.POWERED)) return;
        launchers.remove(player);
        var pad = Vec3.atBottomCenterOf(launch.origin.offset(PearlLauncher.PAD));
        if (player.position().distanceToSqr(pad) > 2.5 * 2.5) {
            feedback(player, "Stand on the gold launch pad.");
            return;
        }
        if (!(world.getBlockEntity(launch.origin.offset(PearlLauncher.BARREL)) instanceof BarrelBlockEntity barrel))
            return;
        int slot = 0;
        while (slot < barrel.getContainerSize() && !barrel.getItem(slot).is(Items.ENDER_PEARL)) slot++;
        if (slot == barrel.getContainerSize()) {
            feedback(player, "Load an ender pearl into the launcher's barrel.");
            return;
        }
        try {
            var feet = FarlandsCommand.destination(world, FarlandsTerrain.Stage.PLAINS);
            world.sendParticles(ParticleTypes.PORTAL, pad.x, pad.y + .5, pad.z, 56, .7, .6, .7, .3);
            if (player.teleportTo(
                    world, feet.getX() + .5, feet.getY(), feet.getZ() + .5, Set.of(), player.getYRot(), player.getXRot(), true)) {
                barrel.removeItem(slot, 1);
                player.setDeltaMovement(Vec3.ZERO);
                player.resetFallDistance();
                player.stopFallFlying();
                feedback(player, "Pearl launch complete. Farlands entrance.");
            }
        } catch (CommandSyntaxException error) {
            feedback(player, error.getMessage());
        }
    }
}
