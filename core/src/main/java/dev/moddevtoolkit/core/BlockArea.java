package dev.moddevtoolkit.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A box of block states, rendered as text layers that an agent can read and grep without NBT tools. */
public final class BlockArea {
    /** Digits are reserved for water, '.' for air and '?' for blocks that ran out of symbols. */
    private static final String SYMBOLS =
        "#ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz@$%&*+=<>^!:;/\\()[]{}~-_,'\"`";

    public final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    private final int[] cells;
    private final List<String> states = new ArrayList<>();
    private final Map<String, Integer> ids = new HashMap<>();

    public BlockArea(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.cells = new int[sizeX * sizeY * sizeZ];
    }

    /** @param state for example {@code minecraft:water[level=8]} */
    public void set(int x, int y, int z, String state) {
        Integer id = ids.get(state);
        if (id == null) {
            id = states.size();
            states.add(state);
            ids.put(state, id);
        }
        cells[index(x, y, z)] = id;
    }

    public String get(int x, int y, int z) {
        return states.get(cells[index(x, y, z)]);
    }

    private int index(int x, int y, int z) {
        return ((y - minY) * sizeZ + (z - minZ)) * sizeX + (x - minX);
    }

    static String block(String state) {
        int bracket = state.indexOf('[');
        return bracket < 0 ? state : state.substring(0, bracket);
    }

    static boolean isAir(String block) {
        return block.equals("minecraft:air") || block.equals("minecraft:cave_air") || block.equals("minecraft:void_air");
    }

    /** Full block states with counts, most frequent first. */
    public Map<String, Integer> stateCounts() {
        return count(false);
    }

    /** Block ids with counts, most frequent first. */
    public Map<String, Integer> blockCounts() {
        return count(true);
    }

    private Map<String, Integer> count(boolean blocksOnly) {
        int[] perState = new int[states.size()];
        for (int cell : cells) perState[cell]++;
        Map<String, Integer> sums = new HashMap<>();
        for (int i = 0; i < perState.length; i++) {
            if (perState[i] > 0) sums.merge(blocksOnly ? block(states.get(i)) : states.get(i), perState[i], Integer::sum);
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(sums.entrySet());
        sorted.sort(Comparator.comparing((Map.Entry<String, Integer> e) -> -e.getValue()).thenComparing(Map.Entry::getKey));
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : sorted) out.put(e.getKey(), e.getValue());
        return out;
    }

    public String toText() {
        Map<String, Integer> counts = blockCounts();
        Map<String, Character> symbols = new LinkedHashMap<>();
        int next = 0;
        for (String block : counts.keySet()) {
            if (isAir(block)) symbols.put(block, '.');
            else if (!block.equals("minecraft:water")) symbols.put(block, next < SYMBOLS.length() ? SYMBOLS.charAt(next++) : '?');
        }

        StringBuilder out = new StringBuilder();
        out.append("# Blocks in x ").append(minX).append("..").append(minX + sizeX - 1)
            .append(", y ").append(minY).append("..").append(minY + sizeY - 1)
            .append(", z ").append(minZ).append("..").append(minZ + sizeZ - 1).append('\n');
        out.append("# Layers go from top to bottom. Each row is one z; the first character after '|' is x=")
            .append(minX).append(", x grows to the right (east), z grows down (south).\n");
        out.append("# Digits are water: 0 = source, 1-7 = flowing (7 is the thinnest), 8 = falling.\n");
        out.append("# Exact block states are in area.nbt and state_counts.txt.\n\n## Legend\n");
        for (Map.Entry<String, Character> e : symbols.entrySet()) {
            out.append(e.getValue()).append(' ').append(e.getKey()).append(' ').append(counts.get(e.getKey())).append('\n');
        }
        if (counts.containsKey("minecraft:water")) out.append("0-8 minecraft:water ").append(counts.get("minecraft:water")).append('\n');

        char[] charOfState = new char[states.size()];
        for (int i = 0; i < charOfState.length; i++) charOfState[i] = symbol(states.get(i), symbols);

        StringBuilder rare = new StringBuilder();
        out.append("\n## Layers\n");
        int width = Math.max(String.valueOf(minZ).length(), String.valueOf(minZ + sizeZ - 1).length());
        for (int y = minY + sizeY - 1; y >= minY; y--) {
            int start = index(minX, y, minZ);
            char first = charOfState[cells[start]];
            boolean uniform = first != '?';
            for (int i = start; uniform && i < start + sizeX * sizeZ; i++) uniform = charOfState[cells[i]] == first;
            if (uniform) {
                out.append("y=").append(y).append(" all ").append(first).append('\n');
                continue;
            }
            out.append("y=").append(y).append('\n');
            for (int z = minZ; z < minZ + sizeZ; z++) {
                String label = String.valueOf(z);
                out.append("z=").append(label);
                for (int i = label.length(); i < width; i++) out.append(' ');
                out.append(" |");
                for (int x = minX; x < minX + sizeX; x++) {
                    char c = charOfState[cells[index(x, y, z)]];
                    out.append(c);
                    if (c == '?') rare.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(get(x, y, z)).append('\n');
                }
                out.append('\n');
            }
        }
        if (rare.length() > 0) out.append("\n## Blocks shown as ? (x y z state)\n").append(rare);
        return out.toString();
    }

    private static char symbol(String state, Map<String, Character> symbols) {
        String block = block(state);
        if (!block.equals("minecraft:water")) return symbols.get(block);
        int at = state.indexOf("level=");
        if (at < 0) return '0';
        int level = Integer.parseInt(state.substring(at + 6).replaceAll("[^0-9].*", ""));
        return (char) ('0' + Math.min(level, 8));
    }
}
