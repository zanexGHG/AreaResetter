package dev.zanex.arearesetter.area;

import com.google.gson.JsonObject;

public record BlockChange(int x, int y, int z, String blockData) {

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