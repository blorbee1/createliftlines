package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.content.cable.CableItem;
import com.blorbee.liftlines.content.cable.CableStrength;
import com.tterrag.registrate.util.entry.ItemEntry;

import static com.blorbee.liftlines.CreateLiftLines.REGISTRATE;

public final class CLLItems {
    public static final ItemEntry<CableItem> IRON_CABLE =
        REGISTRATE.item("iron_cable", p -> new CableItem(p, CableStrength.IRON))
            .lang("Iron Cable")
            .register();

    public static final ItemEntry<CableItem> REINFORCED_CABLE =
        REGISTRATE.item("reinforced_cable", p -> new CableItem(p, CableStrength.REINFORCED))
            .lang("Reinforced Cable")
            .register();

    public static final ItemEntry<CableItem> FLEXIBLE_CABLE =
        REGISTRATE.item("flexible_cable", p -> new CableItem(p, CableStrength.FLEXIBLE))
            .lang("Flexible Cable")
            .register();

    public static void register() {}
}
