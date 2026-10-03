package dev.zanex.arearesetter.area;

import com.google.gson.JsonObject;

public final class BlockChange {
    private final int x;
    private final int y;
    private final int z;
    private final String blockData;

    public BlockChange(int x, int y, int z, String blockData) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.blockData = blockData;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public String blockData() {
        return blockData;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("y", y);
        json.addProperty("z", z);
        json.addProperty("data", blockData);
        return json;
    }

    public static BlockChange fromJson(JsonObject json) {
        return new BlockChange(
                json.get("x").getAsInt(),
                json.get("y").getAsInt(),
                json.get("z").getAsInt(),
                json.get("data").getAsString()
        );
    }
}
