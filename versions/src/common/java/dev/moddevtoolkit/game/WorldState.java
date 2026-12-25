package dev.moddevtoolkit.game;

import dev.moddevtoolkit.core.BlockArea;
import dev.moddevtoolkit.core.Report;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
//#if MC >= 1.21.6
import net.minecraft.util.ProblemReporter;
//#endif
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
//#if MC >= 1.21.2
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
//#else
//$$ import net.minecraft.world.level.chunk.storage.ChunkSerializer;
//#endif
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
//#if MC >= 1.21.6
import net.minecraft.world.level.storage.TagValueOutput;
//#endif
import net.minecraft.world.phys.AABB;

/** Reads the world on the thread that owns the level. Only loaded chunks are touched, so nothing new generates. */
final class WorldState {
    private WorldState() {}

    static void read(Report report, Map<String, Object> info, Level level, BlockPos center, int radius, boolean area, Entity target, String teleport) {
        ServerLevel server = level instanceof ServerLevel s ? s : null;
        if (server != null) report.facts.put("seed", String.valueOf(server.getSeed()));
        describeLevel(info, level, server, center);

        StringBuilder where = new StringBuilder();
        where.append("- Biome at " + center.toShortString() + " (center of the saved area): `").append(id(level.getBiome(center))).append("`\n");
        if (info.get("structures_at_center") instanceof List<?> structures && !structures.isEmpty()) {
            where.append("- Structures: ").append(structures).append('\n');
        }
        where.append("- Go there: `").append(teleport).append("`\n");
        report.sections.put("Where", where.toString());

        if (target != null) part(report, "the target entity", () -> target(report, target));
        if (area) area(report, info, level, server, center, radius);
    }

    private static void part(Report report, String what, Runnable action) {
        try {
            action.run();
        } catch (Exception | LinkageError e) {
            ModDevToolkit.LOG.error("Could not read {}", what, e);
            report.gaps.add("Could not read " + what + ": " + e);
        }
    }

    private static void describeLevel(Map<String, Object> info, Level level, ServerLevel server, BlockPos center) {
        info.put("dimension", level.dimension().identifier().toString());
        info.put("height", level.getMinY() + ".." + level.getMaxY());
        info.put("game_time", level.getGameTime());
        info.put("day_time", level.getDefaultClockTime() % 24000);
        info.put("weather", level.isThundering() ? "thunder" : level.isRaining() ? "rain" : "clear");
        info.put("difficulty", level.getDifficulty().getSerializedName());
        if (server == null) return;

        info.put("seed", String.valueOf(server.getSeed()));
        info.put("world_name", server.getServer().getWorldData().getLevelName());
        ChunkGenerator generator = server.getChunkSource().getGenerator();
        info.put("generator", generator.getClass().getName());
        if (generator instanceof NoiseBasedChunkGenerator noise) info.put("noise_settings", id(noise.generatorSettings()));
        info.put("biome_source", generator.getBiomeSource().getClass().getName());
        Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        List<String> structures = new ArrayList<>();
        for (Structure structure : server.structureManager().getAllStructuresAt(center).keySet()) structures.add(String.valueOf(registry.getKey(structure)));
        info.put("structures_at_center", structures);
        info.put("data_packs", new ArrayList<>(server.getServer().getPackRepository().getSelectedIds()));
        Map<String, String> rules = new TreeMap<>();
        //#if MC >= 1.21.11
        server.getGameRules().availableRules().forEach(rule -> rules.put(rule.id(), server.getGameRules().getAsString(rule)));
        //#elseif MC >= 1.21.5
        //$$ CompoundTag tag = server.getGameRules().createTag();
        //$$ for (String key : tag.keySet()) rules.put(key, tag.getStringOr(key, ""));
        //#else
        //$$ CompoundTag tag = server.getGameRules().createTag();
        //$$ for (String key : tag.getAllKeys()) rules.put(key, tag.getString(key));
        //#endif
        info.put("game_rules", rules);
    }

    private static void area(Report report, Map<String, Object> info, Level level, ServerLevel server, BlockPos center, int wanted) {
        int radius = wanted;
        while (radius > 0 && !loaded(level, center, radius)) radius--;
        if (radius < wanted) report.gaps.add("The saved box has radius " + radius + " instead of " + wanted + ": chunks further out were not loaded.");
        int minY = Math.max(level.getMinY(), center.getY() - radius);
        int maxY = Math.min(level.getMaxY(), center.getY() + radius);
        if (!loaded(level, center, radius) || minY > maxY) {
            report.gaps.add("The world around " + Capture.text(center) + " is outside loaded chunks or build height.");
            return;
        }
        BlockPos min = new BlockPos(center.getX() - radius, minY, center.getZ() - radius);
        int side = radius * 2 + 1;
        int height = maxY - minY + 1;
        info.put("area", Map.of("min", Capture.text(min), "size", side + " " + height + " " + side));

        BlockArea blocks = new BlockArea(min.getX(), min.getY(), min.getZ(), side, height, side);
        Map<BlockState, String> names = new java.util.IdentityHashMap<>();
        Map<String, Integer> biomes = new TreeMap<>();
        StringBuilder blockEntities = new StringBuilder("# x y z type nbt\n");
        int blockEntityCount = 0;
        for (BlockPos pos : BlockPos.betweenClosed(min, min.offset(side - 1, height - 1, side - 1))) {
            BlockState state = level.getBlockState(pos);
            blocks.set(pos.getX(), pos.getY(), pos.getZ(), names.computeIfAbsent(state, BlockStateParser::serialize));
            if ((pos.getX() & 3) == 0 && (pos.getY() & 3) == 0 && (pos.getZ() & 3) == 0) biomes.merge(id(level.getBiome(pos)), 1, Integer::sum);
            if (!state.hasBlockEntity()) continue;
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity == null) continue;
            blockEntityCount++;
            blockEntities.append(Capture.text(pos)).append(' ').append(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType())).append(' ');
            try {
                //#if MC >= 1.20.5
                blockEntities.append(entity.saveWithFullMetadata(level.registryAccess()));
                //#else
                //$$ blockEntities.append(entity.saveWithFullMetadata());
                //#endif
            } catch (Exception e) {
                blockEntities.append("!! saving failed: ").append(e);
            }
            blockEntities.append('\n');
        }
        info.put("biomes_in_area", biomes);

        Map<String, Integer> counts = blocks.stateCounts();
        StringBuilder states = new StringBuilder("# count block_state\n");
        counts.forEach((state, count) -> states.append(count).append(' ').append(state).append('\n'));
        report.attachText("world/blocks.txt", "Block layers as text with a legend", blocks.toText());
        report.attachText("world/state_counts.txt", "Exact block states and their counts", states.toString());
        if (blockEntityCount > 0) report.attachText("world/block_entities.txt", blockEntityCount + " block entities with NBT", blockEntities.toString());

        StringBuilder md = new StringBuilder("Box from `" + Capture.text(min) + "`, size " + side + "x" + height + "x" + side + ".\n\n- Blocks: ");
        List<String> top = new ArrayList<>();
        blocks.blockCounts().forEach((block, count) -> {
            if (top.size() < 12) top.add("`" + block + "` " + count);
        });
        md.append(String.join(", ", top)).append('\n').append("- Biomes: ").append(biomes.keySet()).append('\n');

        part(report, "entities in the area", () -> {
            AABB box = new AABB(min.getX(), min.getY(), min.getZ(), min.getX() + side, min.getY() + height, min.getZ() + side);
            List<Entity> entities = level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player));
            Map<String, Integer> kinds = new TreeMap<>();
            StringBuilder lines = new StringBuilder("# type uuid position health nbt\n");
            for (Entity entity : entities) {
                kinds.merge(type(entity), 1, Integer::sum);
                lines.append(type(entity)).append(' ').append(entity.getUUID()).append(' ').append(Capture.text(entity.position())).append(' ')
                    .append(entity instanceof LivingEntity living ? living.getHealth() : "-").append(' ').append(nbt(entity)).append('\n');
            }
            if (!entities.isEmpty()) report.attachText("world/entities.txt", entities.size() + " entities with NBT, players excluded", lines.toString());
            md.append("- Entities: ").append(kinds.isEmpty() ? "none" : kinds).append('\n');
        });
        md.append("- Read it as text: [world/blocks.txt](world/blocks.txt)\n");
        report.sections.put("Area", md.toString());

        part(report, "the structure template", () -> {
            Vec3i size = new Vec3i(side, height, side);
            //#if MC >= 26.4
            if (server == null) {
                report.gaps.add("The structure template needs the server's world; read world/blocks.txt instead.");
                return;
            }
            StructureTemplate template = StructureTemplate.createFromWorld(server, min, size, "", true, List.of());
            //#elseif MC >= 1.21.6
            //$$ StructureTemplate template = new StructureTemplate();
            //$$ template.fillFromWorld(level, min, size, true, List.of());
            //#else
            //$$ StructureTemplate template = new StructureTemplate();
            //$$ template.fillFromWorld(level, min, size, true, null);
            //#endif
            CompoundTag tag = template.save(new CompoundTag());
            net.minecraft.nbt.NbtUtils.addCurrentDataVersion(tag);
            report.attach("world/area.nbt", "The box as a structure template for `/place template`", file -> write(tag, file));
        });
        if (server == null || !ModDevToolkit.settings().chunkNbt) return;
        int last = radius;
        part(report, "chunk NBT", () -> {
            for (int x = (center.getX() - last) >> 4; x <= (center.getX() + last) >> 4; x++) {
                for (int z = (center.getZ() - last) >> 4; z <= (center.getZ() + last) >> 4; z++) {
                    //#if MC >= 1.21.2
                    CompoundTag tag = SerializableChunkData.copyOf(server, server.getChunk(x, z)).write();
                    //#else
                    //$$ CompoundTag tag = ChunkSerializer.write(server, server.getChunk(x, z));
                    //#endif
                    report.attach("world/chunks/" + x + "_" + z + ".nbt", "Exact NBT of chunk " + x + " " + z, file -> write(tag, file));
                }
            }
        });
    }

    private static boolean loaded(Level level, BlockPos center, int radius) {
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                if (!level.hasChunk(x, z)) return false;
            }
        }
        return true;
    }

    private static String type(Entity entity) {
        return String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    private static void write(CompoundTag tag, Path file) throws IOException {
        //#if MC >= 1.20.3
        NbtIo.writeCompressed(tag, file);
        //#else
        //$$ NbtIo.writeCompressed(tag, file.toFile());
        //#endif
    }

    static String id(Holder<?> holder) {
        return holder.unwrapKey().map(key -> key.identifier().toString()).orElse("unregistered");
    }

    static CompoundTag save(Entity entity) {
        //#if MC >= 1.21.6
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        entity.saveWithoutId(output);
        return output.buildResult();
        //#else
        //$$ return entity.saveWithoutId(new CompoundTag());
        //#endif
    }

    private static String nbt(Entity entity) {
        try {
            return save(entity).toString();
        } catch (Exception e) {
            return "!! saving failed: " + e;
        }
    }

    private static void target(Report report, Entity entity) {
        StringBuilder text = new StringBuilder();
        text.append("type: ").append(type(entity)).append("\nclass: ").append(entity.getClass().getName())
            .append("\nname: ").append(entity.getName().getString()).append("\nuuid: ").append(entity.getUUID())
            .append("\nposition: ").append(Capture.text(entity.position())).append("\nmotion: ").append(entity.getDeltaMovement())
            .append("\nsize: ").append(entity.getBbWidth()).append(" x ").append(entity.getBbHeight())
            .append("\npose: ").append(entity.getPose()).append("\non_ground: ").append(entity.onGround())
            .append("\nin_water: ").append(entity.isInWater()).append('\n');
        if (entity instanceof LivingEntity living) {
            text.append("health: ").append(living.getHealth()).append(" / ").append(living.getMaxHealth())
                .append("\neffects: ").append(living.getActiveEffects()).append('\n');
        }
        String running = "";
        if (entity instanceof Mob mob && !entity.level().isClientSide()) {
            text.append("attack_target: ").append(mob.getTarget()).append("\nno_ai: ").append(mob.isNoAi()).append('\n');
            var path = mob.getNavigation().getPath();
            text.append("path: ").append(path == null ? "none" : "to " + Capture.text(path.getTarget()) + ", node " + path.getNextNodeIndex() + " of " + path.getNodeCount() + ", reaches: " + path.canReach()).append('\n');
            goals(text, "goals", mob.goalSelector);
            goals(text, "target_goals", mob.targetSelector);
            text.append("brain_activities: ").append(mob.getBrain().getActiveNonCoreActivity().map(Object::toString).orElse("none")).append('\n');
            running = "\n- Running goals: " + mob.goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning)
                .map(g -> "`" + g.getGoal().getClass().getSimpleName() + "`").toList();
        }
        text.append("nbt: ").append(nbt(entity)).append('\n');
        report.attachText("target_entity.txt", "The entity under the crosshair: AI, path, NBT", text.toString());
        report.facts.put("target_entity", type(entity));
        report.sections.put("Target entity", "- `" + type(entity) + "` at " + Capture.text(entity.position()) + running
            + "\n- Details: [target_entity.txt](target_entity.txt)");
    }

    private static void goals(StringBuilder text, String title, GoalSelector selector) {
        text.append(title).append(" (priority, class, * = running):\n");
        selector.getAvailableGoals().stream().sorted(java.util.Comparator.comparingInt(WrappedGoal::getPriority)).forEach(goal ->
            text.append("  ").append(goal.getPriority()).append(' ').append(goal.getGoal().getClass().getName()).append(goal.isRunning() ? " *" : "").append('\n'));
    }
}
