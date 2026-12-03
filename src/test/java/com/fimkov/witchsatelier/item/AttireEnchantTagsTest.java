package com.fimkov.witchsatelier.item;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every wearable must sit in the generic armor enchanting tags and in exactly its own slot tag. */
class AttireEnchantTagsTest {
    private static final Path DIR = Path.of("src/main/resources/data/minecraft/tags/item/enchantable");

    private static Set<String> read(String name) throws Exception {
        Matcher m = Pattern.compile("\"witchsatelier:([a-z_]+)\"").matcher(Files.readString(DIR.resolve(name + ".json")));
        Set<String> out = new HashSet<>();
        while (m.find()) out.add(m.group(1));
        return out;
    }

    @Test
    void slotTagsPartitionTheArmorTag() throws Exception {
        Set<String> armor = read("armor");
        Set<String> slots = new HashSet<>();
        for (String s : new String[]{"head_armor", "chest_armor", "foot_armor"}) {
            Set<String> part = read(s);
            assertTrue(armor.containsAll(part), s);
            for (String id : part) assertTrue(slots.add(id), id + " is in two slot tags");
        }
        assertEquals(armor, slots);
    }

    @Test
    void everyWearableCanBeMendedAndBound() throws Exception {
        Set<String> armor = read("armor");
        assertEquals(armor, read("durability"));
        assertEquals(armor, read("equippable"));
        assertTrue(armor.contains("witch_boots") && armor.contains("brimhat_mask") && armor.contains("wingcloak"));
    }
}
